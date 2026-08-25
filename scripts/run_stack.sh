#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="$ROOT_DIR/docker-compose.yml"

usage() {
  cat <<'EOF'
Usage:
  ./scripts/run_stack.sh up
  ./scripts/run_stack.sh down
  ./scripts/run_stack.sh logs
  ./scripts/run_stack.sh ps

Commands:
  up    Build images and start backend/frontend containers
  down  Stop and remove containers
  logs  Follow compose logs
  ps    Show compose service status
EOF
}

require_docker() {
  command -v docker >/dev/null 2>&1 || {
    echo "docker command is required" >&2
    exit 1
  }
  docker compose version >/dev/null 2>&1 || {
    echo "docker compose plugin is required" >&2
    exit 1
  }
}

main() {
  local command="${1:-up}"

  require_docker

  case "$command" in
    up)
      mkdir -p "$ROOT_DIR/backend-data"
      docker compose -f "$COMPOSE_FILE" up --build -d
      echo "Frontend: http://localhost:5173"
      echo "Backend:  http://localhost:8080"
      ;;
    down)
      docker compose -f "$COMPOSE_FILE" down
      ;;
    logs)
      docker compose -f "$COMPOSE_FILE" logs -f
      ;;
    ps)
      docker compose -f "$COMPOSE_FILE" ps
      ;;
    *)
      usage
      exit 1
      ;;
  esac
}

main "$@"
