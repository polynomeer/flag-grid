#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MAVEN_REPO_LOCAL="${MAVEN_REPO_LOCAL:-$ROOT_DIR/.m2/repository}"
KEEP_STACK="${KEEP_STACK:-false}"
STACK_STARTED="false"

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
    "$ROOT_DIR/scripts/run_stack.sh" down >/dev/null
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
  echo "[1/4] backend tests"
  mvn -pl backend -Dmaven.repo.local="$MAVEN_REPO_LOCAL" test
}

run_frontend_build() {
  echo "[2/4] frontend build"
  (
    cd "$ROOT_DIR/frontend"
    npm run build
  )
}

start_stack() {
  echo "[3/4] docker stack up"
  local output backend_url
  output="$("$ROOT_DIR/scripts/run_stack.sh" up)"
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
  echo "[4/4] api smoke"
  BASE_URL="$BACKEND_URL" "$ROOT_DIR/scripts/smoke_run.sh"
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

  if [[ "$KEEP_STACK" == "true" ]]; then
    echo "Health check passed. Stack is still running at $BACKEND_URL"
  else
    echo "Health check passed. Stack will be stopped."
  fi
}

main "$@"
