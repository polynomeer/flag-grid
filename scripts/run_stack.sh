#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="$ROOT_DIR/docker-compose.yml"
DEFAULT_BACKEND_PORT=8080
DEFAULT_FRONTEND_PORT=5173
DEFAULT_BACKEND_DATA_DIR="$ROOT_DIR/backend-data"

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

Environment:
  BACKEND_PORT      Preferred backend host port
  FRONTEND_PORT     Preferred frontend host port
  BACKEND_DATA_DIR  Backend local data directory (default: ./backend-data)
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

port_in_use() {
  local port="$1"
  lsof -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1
}

find_available_port() {
  local start_port="$1"
  local port="$start_port"
  while port_in_use "$port"; do
    port=$((port + 1))
  done
  echo "$port"
}

main() {
  local command="${1:-up}"

  require_docker

  case "$command" in
    up)
      local backend_port frontend_port backend_data_dir
      backend_port="$(find_available_port "${BACKEND_PORT:-$DEFAULT_BACKEND_PORT}")"
      frontend_port="$(find_available_port "${FRONTEND_PORT:-$DEFAULT_FRONTEND_PORT}")"
      backend_data_dir="${BACKEND_DATA_DIR:-$DEFAULT_BACKEND_DATA_DIR}"

      if [ "$frontend_port" -eq "$backend_port" ]; then
        frontend_port="$(find_available_port "$((frontend_port + 1))")"
      fi

      mkdir -p "$backend_data_dir"
      BACKEND_PORT="$backend_port" FRONTEND_PORT="$frontend_port" BACKEND_DATA_DIR="$backend_data_dir" docker compose -f "$COMPOSE_FILE" up --build -d
      echo "Frontend: http://localhost:$frontend_port"
      echo "Backend:  http://localhost:$backend_port"
      ;;
    down)
      BACKEND_DATA_DIR="${BACKEND_DATA_DIR:-$DEFAULT_BACKEND_DATA_DIR}" docker compose -f "$COMPOSE_FILE" down
      ;;
    logs)
      BACKEND_DATA_DIR="${BACKEND_DATA_DIR:-$DEFAULT_BACKEND_DATA_DIR}" docker compose -f "$COMPOSE_FILE" logs -f
      ;;
    ps)
      BACKEND_DATA_DIR="${BACKEND_DATA_DIR:-$DEFAULT_BACKEND_DATA_DIR}" docker compose -f "$COMPOSE_FILE" ps
      ;;
    *)
      usage
      exit 1
      ;;
  esac
}

main "$@"
