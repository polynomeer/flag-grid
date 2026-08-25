#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/flaggrid-redis-smoke.XXXXXX")"
RUN_ID="$(python3 - <<'PY'
import uuid
print(uuid.uuid4().hex[:8])
PY
)"
NETWORK_NAME="flaggrid-redis-smoke-$RUN_ID"
POSTGRES_NAME="flaggrid-redis-db-$RUN_ID"
REDIS_NAME="flaggrid-redis-broker-$RUN_ID"
BACKEND_A_NAME="flaggrid-backend-a-$RUN_ID"
BACKEND_B_NAME="flaggrid-backend-b-$RUN_ID"
POSTGRES_VOLUME="flaggrid-redis-db-$RUN_ID"
BACKEND_A_PORT="${BACKEND_A_PORT:-18081}"
BACKEND_B_PORT="${BACKEND_B_PORT:-18082}"
POSTGRES_IMAGE="${POSTGRES_IMAGE:-postgres:16-alpine}"
REDIS_IMAGE="${REDIS_IMAGE:-redis:7-alpine}"
BACKEND_IMAGE="${BACKEND_IMAGE:-flaggrid/backend:dev}"
BUILD_BACKEND_IMAGE="${BUILD_BACKEND_IMAGE:-true}"
KEEP_STACK="${KEEP_STACK:-false}"
LAST_BODY_FILE=""
LAST_STATUS=""

cleanup() {
  if [[ "$KEEP_STACK" == "true" ]]; then
    echo "Redis smoke stack is still running."
    echo "backend-a: http://localhost:$BACKEND_A_PORT"
    echo "backend-b: http://localhost:$BACKEND_B_PORT"
    return
  fi

  docker rm -f "$BACKEND_A_NAME" "$BACKEND_B_NAME" "$REDIS_NAME" "$POSTGRES_NAME" >/dev/null 2>&1 || true
  docker network rm "$NETWORK_NAME" >/dev/null 2>&1 || true
  docker volume rm "$POSTGRES_VOLUME" >/dev/null 2>&1 || true
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

usage() {
  cat <<EOF
Usage:
  ./scripts/redis_live_smoke.sh

Environment:
  BACKEND_A_PORT  Host port for backend A (default: 18081)
  BACKEND_B_PORT  Host port for backend B (default: 18082)
  KEEP_STACK      true면 검증 후 컨테이너를 유지
  BACKEND_IMAGE   Backend image tag (default: flaggrid/backend:dev)
  BUILD_BACKEND_IMAGE true면 검증 전에 backend 이미지를 재빌드 (default: true)
EOF
}

require_command() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "required command not found: $1" >&2
    exit 1
  }
}

ensure_backend_image() {
  if [[ "$BUILD_BACKEND_IMAGE" == "true" ]]; then
    echo "building fresh backend image: $BACKEND_IMAGE"
    docker compose -f "$ROOT_DIR/docker-compose.yml" build backend >/dev/null
    return
  fi

  if docker image inspect "$BACKEND_IMAGE" >/dev/null 2>&1; then
    return
  fi

  echo "backend image not found locally, building $BACKEND_IMAGE"
  docker compose -f "$ROOT_DIR/docker-compose.yml" build backend >/dev/null
}

request() {
  local method="$1"
  local base_url="$2"
  local path="$3"
  local cookie_file="${4:-}"
  local body="${5:-}"
  local idempotency_key="${6:-}"
  local output_file
  output_file="$TMP_DIR/response-$(python3 - <<'PY'
import uuid
print(uuid.uuid4().hex)
PY
).json"

  local args=(
    -sS
    -X "$method"
    -H "Content-Type: application/json"
    -o "$output_file"
    -w "%{http_code}"
  )

  if [[ -n "$cookie_file" ]]; then
    args+=(-b "$cookie_file" -c "$cookie_file")
  fi

  if [[ -n "$body" ]]; then
    args+=(-d "$body")
  fi

  if [[ -n "$idempotency_key" ]]; then
    args+=(-H "Idempotency-Key: $idempotency_key")
  fi

  local status
  if ! status="$(curl "${args[@]}" "$base_url$path" 2>"$TMP_DIR/curl.stderr")"; then
    cat "$TMP_DIR/curl.stderr" >&2
    LAST_BODY_FILE=""
    LAST_STATUS="000"
    return 0
  fi

  LAST_BODY_FILE="$output_file"
  LAST_STATUS="$status"
}

expect_status() {
  local actual="$1"
  local expected="$2"
  local context="$3"
  if [[ "$actual" != "$expected" ]]; then
    echo "[$context] expected HTTP $expected but got $actual" >&2
    if [[ -n "$LAST_BODY_FILE" && -f "$LAST_BODY_FILE" ]]; then
      cat "$LAST_BODY_FILE" >&2
    fi
    exit 1
  fi
}

json_field() {
  local expr="$1"
  python3 - "$LAST_BODY_FILE" "$expr" <<'PY'
import json
import sys

path = sys.argv[2].split(".")
with open(sys.argv[1], "r", encoding="utf-8") as fh:
    data = json.load(fh)

cur = data
for part in path:
    if part.isdigit():
        cur = cur[int(part)]
    else:
        cur = cur[part]
if isinstance(cur, bool):
    print("true" if cur else "false")
else:
    print(cur)
PY
}

wait_for_health() {
  local base_url="$1"
  local label="$2"
  local attempt=1
  while [[ $attempt -le 40 ]]; do
    request GET "$base_url" /api/v1/health
    if [[ "$LAST_STATUS" == "200" ]]; then
      return 0
    fi
    sleep 1
    attempt=$((attempt + 1))
  done

  echo "$label did not become healthy in time: $base_url" >&2
  docker logs "$BACKEND_A_NAME" --tail 80 >&2 || true
  docker logs "$BACKEND_B_NAME" --tail 80 >&2 || true
  exit 1
}

start_stack() {
  docker network create "$NETWORK_NAME" >/dev/null
  docker volume create "$POSTGRES_VOLUME" >/dev/null

  docker run -d \
    --name "$POSTGRES_NAME" \
    --network "$NETWORK_NAME" \
    -e POSTGRES_DB=flaggrid \
    -e POSTGRES_USER=flaggrid \
    -e POSTGRES_PASSWORD=flaggrid \
    -v "$POSTGRES_VOLUME:/var/lib/postgresql/data" \
    "$POSTGRES_IMAGE" >/dev/null

  docker run -d \
    --name "$REDIS_NAME" \
    --network "$NETWORK_NAME" \
    "$REDIS_IMAGE" >/dev/null

  local common_env=(
    -e SPRING_DATASOURCE_URL=jdbc:postgresql://$POSTGRES_NAME:5432/flaggrid
    -e SPRING_DATASOURCE_DRIVER_CLASS_NAME=org.postgresql.Driver
    -e SPRING_DATASOURCE_USERNAME=flaggrid
    -e SPRING_DATASOURCE_PASSWORD=flaggrid
    -e SPRING_DATA_REDIS_HOST=$REDIS_NAME
    -e SPRING_DATA_REDIS_PORT=6379
    -e FLAGGRID_REALTIME_REDIS_ENABLED=true
    -e FLAGGRID_ATTACHMENTS_PROVIDER=local
    -e FLAGGRID_ATTACHMENTS_LOCAL_ROOT=/tmp/attachments
  )

  docker run -d \
    --name "$BACKEND_A_NAME" \
    --network "$NETWORK_NAME" \
    -p "$BACKEND_A_PORT:8080" \
    "${common_env[@]}" \
    "$BACKEND_IMAGE" >/dev/null

  docker run -d \
    --name "$BACKEND_B_NAME" \
    --network "$NETWORK_NAME" \
    -p "$BACKEND_B_PORT:8080" \
    "${common_env[@]}" \
    "$BACKEND_IMAGE" >/dev/null
}

seed_competition() {
  local admin_cookie="$TMP_DIR/admin.cookie"
  local player_cookie="$TMP_DIR/player.cookie"
  local base_a="http://localhost:$BACKEND_A_PORT"

  request POST "$base_a" /api/v1/auth/login "$admin_cookie" '{"username":"admin","password":"admin123!"}'
  expect_status "$LAST_STATUS" "200" "admin login"

  request POST "$base_a" /api/v1/auth/login "$player_cookie" '{"username":"player","password":"player123!"}'
  expect_status "$LAST_STATUS" "200" "player login"

  request POST "$base_a" /api/v1/competitions "$admin_cookie" "{\"slug\":\"redis-$RUN_ID\",\"title\":\"Redis Smoke $RUN_ID\",\"mode\":\"JEOPARDY\"}"
  expect_status "$LAST_STATUS" "201" "competition create"
  COMPETITION_ID="$(json_field id)"

  request POST "$base_a" "/api/v1/competitions/$COMPETITION_ID/challenges" "$admin_cookie" "{\"slug\":\"live-$RUN_ID\",\"title\":\"Live Fanout $RUN_ID\",\"category\":\"misc\",\"bodyMarkdown\":\"redis fanout probe\",\"score\":100,\"flag\":\"FLAG{$RUN_ID}\"}"
  expect_status "$LAST_STATUS" "201" "challenge create"
  CHALLENGE_ID="$(json_field id)"

  request POST "$base_a" "/api/v1/competitions/$COMPETITION_ID/transitions" "$admin_cookie" '{"targetStatus":"READY"}'
  expect_status "$LAST_STATUS" "200" "competition ready"
  request POST "$base_a" "/api/v1/competitions/$COMPETITION_ID/transitions" "$admin_cookie" '{"targetStatus":"RUNNING"}'
  expect_status "$LAST_STATUS" "200" "competition running"
  request POST "$base_a" "/api/v1/competitions/$COMPETITION_ID/challenges/$CHALLENGE_ID/transitions" "$admin_cookie" '{"targetStatus":"OPEN"}'
  expect_status "$LAST_STATUS" "200" "challenge open"

  request POST "$base_a" "/api/v1/competitions/$COMPETITION_ID/teams" "$player_cookie" "{\"name\":\"redis-team-$RUN_ID\"}"
  expect_status "$LAST_STATUS" "201" "team create"
  TEAM_ID="$(json_field id)"
}

wait_for_live_event() {
  local event_file="$1"
  local pattern="$2"
  local attempt=1
  while [[ $attempt -le 40 ]]; do
    if [[ -f "$event_file" ]] && grep -Eq "$pattern" "$event_file"; then
      return 0
    fi
    sleep 0.5
    attempt=$((attempt + 1))
  done

  echo "expected SSE pattern not observed: $pattern" >&2
  [[ -f "$event_file" ]] && cat "$event_file" >&2
  exit 1
}

run_probe() {
  local base_a="http://localhost:$BACKEND_A_PORT"
  local base_b="http://localhost:$BACKEND_B_PORT"
  local admin_cookie="$TMP_DIR/admin.cookie"
  local player_cookie="$TMP_DIR/player.cookie"
  local sse_file="$TMP_DIR/live-b.sse"

  : >"$sse_file"
  curl -sN "$base_b/api/v1/competitions/$COMPETITION_ID/events/live" >"$sse_file" &
  local sse_pid=$!

  sleep 1

  request POST "$base_a" "/api/v1/competitions/$COMPETITION_ID/challenges/$CHALLENGE_ID/submissions" "$player_cookie" "{\"teamId\":$TEAM_ID,\"flag\":\"FLAG{$RUN_ID}\"}" "$(uuidgen | tr '[:upper:]' '[:lower:]')"
  expect_status "$LAST_STATUS" "200" "cross-instance flag submit"

  wait_for_live_event "$sse_file" "event: ?submission\\.correct"
  wait_for_live_event "$sse_file" "\"teamName\":\"redis-team-$RUN_ID\""

  request GET "$base_b" "/api/v1/competitions/$COMPETITION_ID/leaderboard"
  expect_status "$LAST_STATUS" "200" "leaderboard from backend-b"
  local top_team top_score
  top_team="$(json_field items.0.teamName)"
  top_score="$(json_field items.0.totalScore)"
  [[ "$top_team" == "redis-team-$RUN_ID" ]] || {
    echo "unexpected leaderboard team from backend-b: $top_team" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }
  [[ "$top_score" == "100" ]] || {
    echo "unexpected leaderboard score from backend-b: $top_score" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }

  kill "$sse_pid" >/dev/null 2>&1 || true
  wait "$sse_pid" 2>/dev/null || true

  echo "[live] backend-b observed submission.correct for redis-team-$RUN_ID"
  echo "[leaderboard] backend-b reported redis-team-$RUN_ID=100"
}

main() {
  if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
  fi

  require_command docker
  require_command curl
  require_command python3
  require_command uuidgen

  ensure_backend_image
  start_stack
  wait_for_health "http://localhost:$BACKEND_A_PORT" "backend-a"
  wait_for_health "http://localhost:$BACKEND_B_PORT" "backend-b"
  seed_competition
  run_probe
  echo "Redis live smoke passed"
}

main "$@"
