#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/flaggrid-smoke.XXXXXX")"
ADMIN_COOKIE="$TMP_DIR/admin.cookie"
PLAYER_COOKIE="$TMP_DIR/player.cookie"
LAST_BODY_FILE=""
LAST_STATUS=""

cleanup() {
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

usage() {
  cat <<EOF
Usage:
  ./scripts/smoke_run.sh

Environment:
  BASE_URL   Backend base URL (default: http://localhost:8080)
EOF
}

require_command() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "required command not found: $1" >&2
    exit 1
  }
}

request() {
  local method="$1"
  local path="$2"
  local cookie_file="${3:-}"
  local body="${4:-}"
  local idempotency_key="${5:-}"
  local output_file
  output_file="$TMP_DIR/response-$(date +%s%N).json"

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
  if ! status="$(curl "${args[@]}" "$BASE_URL$path" 2>"$TMP_DIR/curl.stderr")"; then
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
    if [[ -n "${LAST_BODY_FILE:-}" && -f "$LAST_BODY_FILE" ]]; then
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

random_slug() {
  python3 - <<'PY'
import uuid
print(uuid.uuid4().hex[:8])
PY
}

main() {
  if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
  fi

  require_command curl
  require_command python3

  echo "Smoke target: $BASE_URL"

  local health_attempt=1
  while [[ $health_attempt -le 20 ]]; do
    request GET /api/v1/health
    status="$LAST_STATUS"
    if [[ "$status" == "200" ]]; then
      break
    fi
    sleep 1
    health_attempt=$((health_attempt + 1))
  done

  local run_id competition_slug challenge_slug team_name submission_key
  run_id="$(random_slug)"
  competition_slug="smoke-$run_id"
  challenge_slug="challenge-$run_id"
  team_name="team-$run_id"
  submission_key="$(python3 - <<'PY'
import uuid
print(uuid.uuid4())
PY
)"

  expect_status "$status" "200" "health"
  [[ "$(json_field status)" == "UP" ]] || {
    echo "[health] expected status=UP" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }

  request POST /api/v1/auth/login "$ADMIN_COOKIE" "{\"username\":\"admin\",\"password\":\"admin123!\"}"
  status="$LAST_STATUS"
  expect_status "$status" "200" "admin login"

  request POST /api/v1/auth/login "$PLAYER_COOKIE" "{\"username\":\"player\",\"password\":\"player123!\"}"
  status="$LAST_STATUS"
  expect_status "$status" "200" "player login"

  request POST /api/v1/competitions "$ADMIN_COOKIE" "{\"slug\":\"$competition_slug\",\"title\":\"Smoke $run_id\",\"mode\":\"JEOPARDY\"}"
  status="$LAST_STATUS"
  expect_status "$status" "201" "competition create"
  local competition_id
  competition_id="$(json_field id)"

  request POST "/api/v1/competitions/$competition_id/challenges" "$ADMIN_COOKIE" "{\"slug\":\"$challenge_slug\",\"title\":\"Smoke Challenge\",\"category\":\"misc\",\"bodyMarkdown\":\"Solve me\",\"score\":100,\"flag\":\"FLAG{$run_id}\"}"
  status="$LAST_STATUS"
  expect_status "$status" "201" "challenge create"
  local challenge_id
  challenge_id="$(json_field id)"

  request POST "/api/v1/competitions/$competition_id/transitions" "$ADMIN_COOKIE" '{"targetStatus":"READY"}'
  status="$LAST_STATUS"
  expect_status "$status" "200" "competition ready"

  request POST "/api/v1/competitions/$competition_id/transitions" "$ADMIN_COOKIE" '{"targetStatus":"RUNNING"}'
  status="$LAST_STATUS"
  expect_status "$status" "200" "competition running"

  request POST "/api/v1/competitions/$competition_id/challenges/$challenge_id/transitions" "$ADMIN_COOKIE" '{"targetStatus":"OPEN"}'
  status="$LAST_STATUS"
  expect_status "$status" "200" "challenge open"

  request POST "/api/v1/competitions/$competition_id/teams" "$PLAYER_COOKIE" "{\"name\":\"$team_name\"}"
  status="$LAST_STATUS"
  expect_status "$status" "201" "team create"
  local team_id
  team_id="$(json_field id)"

  request POST "/api/v1/competitions/$competition_id/challenges/$challenge_id/submissions" "$PLAYER_COOKIE" "{\"teamId\":$team_id,\"flag\":\"FLAG{$run_id}\"}" "$submission_key"
  status="$LAST_STATUS"
  expect_status "$status" "200" "flag submit"
  [[ "$(json_field result)" == "CORRECT" ]] || {
    echo "[flag submit] expected result=CORRECT" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }

  request GET "/api/v1/competitions/$competition_id/leaderboard" "$PLAYER_COOKIE"
  status="$LAST_STATUS"
  expect_status "$status" "200" "leaderboard"
  [[ "$(json_field items.0.teamId)" == "$team_id" ]] || {
    echo "[leaderboard] expected first teamId=$team_id" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }

  echo "Smoke scenario passed"
  echo "competition_id=$competition_id"
  echo "challenge_id=$challenge_id"
  echo "team_id=$team_id"
}

main "$@"
