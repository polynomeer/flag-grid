#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KEEP_STACK="${KEEP_STACK:-false}"
STACK_STARTED="false"

usage() {
  cat <<'EOF'
Usage:
  ./scripts/play_e2e.sh

Environment:
  KEEP_STACK  true면 검증 후 Docker 스택을 유지
EOF
}

wait_for_backend() {
  local backend_url="$1"
  local attempt=1
  while [[ $attempt -le 30 ]]; do
    if curl -fsS "$backend_url/api/v1/health" >/dev/null 2>&1; then
      return 0
    fi
    sleep 1
    attempt=$((attempt + 1))
  done

  echo "backend did not become healthy in time: $backend_url" >&2
  return 1
}

cleanup() {
  if [[ "$STACK_STARTED" == "true" && "$KEEP_STACK" != "true" ]]; then
    "$ROOT_DIR/scripts/run_stack.sh" down >/dev/null
  fi
}
trap cleanup EXIT

main() {
  if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
  fi

  local output frontend_url backend_url
  output="$("$ROOT_DIR/scripts/run_stack.sh" up)"
  STACK_STARTED="true"
  echo "$output"

  frontend_url="$(printf '%s\n' "$output" | awk '/^Frontend:/ {print $2}')"
  backend_url="$(printf '%s\n' "$output" | awk '/^Backend:/ {print $2}')"

  if [[ -z "$frontend_url" || -z "$backend_url" ]]; then
    echo "failed to detect frontend/backend url from run_stack output" >&2
    exit 1
  fi

  wait_for_backend "$backend_url"

  (
    cd "$ROOT_DIR/frontend"
    FRONTEND_BASE_URL="$frontend_url" BACKEND_BASE_URL="$backend_url" npx playwright test "$@"
  )

  if [[ "$KEEP_STACK" == "true" ]]; then
    echo "Playwright E2E passed. Stack is still running."
  else
    echo "Playwright E2E passed. Stack will be stopped."
  fi
}

main "$@"
