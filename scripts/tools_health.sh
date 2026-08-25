#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MAVEN_REPO_LOCAL="${MAVEN_REPO_LOCAL:-$ROOT_DIR/.m2/repository}"
KEEP_STACK="${KEEP_STACK:-false}"
STACK_STARTED="false"
STACK_DATA_DIR=""

usage() {
  cat <<'EOF'
Usage:
  ./scripts/tools_health.sh

Environment:
  MAVEN_REPO_LOCAL  Maven local repository path
  KEEP_STACK        true면 검증 후 Docker 스택을 유지
EOF
}

cleanup() {
  if [[ "$STACK_STARTED" == "true" && "$KEEP_STACK" != "true" ]]; then
    BACKEND_DATA_DIR="$STACK_DATA_DIR" "$ROOT_DIR/scripts/run_stack.sh" down >/dev/null
  fi
  if [[ -n "$STACK_DATA_DIR" && -d "$STACK_DATA_DIR" && "$KEEP_STACK" != "true" ]]; then
    rm -rf "$STACK_DATA_DIR"
  fi
}
trap cleanup EXIT

require_command() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "required command not found: $1" >&2
    exit 1
  }
}

run_backend_tests() {
  echo "[1/5] backend tests"
  mvn -pl backend -Dmaven.repo.local="$MAVEN_REPO_LOCAL" test
}

run_frontend_build() {
  echo "[2/5] frontend build"
  (
    cd "$ROOT_DIR/frontend"
    npm run build
  )
}

start_stack() {
  echo "[3/5] docker stack up"
  local output backend_url
  STACK_DATA_DIR="$(mktemp -d "${TMPDIR:-/tmp}/flaggrid-tools-health-data.XXXXXX")"
  output="$(BACKEND_DATA_DIR="$STACK_DATA_DIR" "$ROOT_DIR/scripts/run_stack.sh" up)"
  STACK_STARTED="true"
  echo "$output"
  backend_url="$(printf '%s\n' "$output" | awk '/^Backend:/ {print $2}')"
  if [[ -z "$backend_url" ]]; then
    echo "failed to detect backend url from run_stack output" >&2
    exit 1
  fi
  BACKEND_URL="$backend_url"
}

run_smoke() {
  echo "[4/5] api smoke"
  BASE_URL="$BACKEND_URL" "$ROOT_DIR/scripts/smoke_run.sh"
}

run_security_regression() {
  echo "[5/5] security regression"
  BASE_URL="$BACKEND_URL" "$ROOT_DIR/scripts/security_regression.sh"
}

main() {
  if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
  fi

  require_command mvn
  require_command npm
  require_command docker

  run_backend_tests
  run_frontend_build
  start_stack
  run_smoke
  run_security_regression

  if [[ "$KEEP_STACK" == "true" ]]; then
    echo "Health check passed. Stack is still running at $BACKEND_URL"
  else
    echo "Health check passed. Stack will be stopped."
  fi
}

main "$@"
