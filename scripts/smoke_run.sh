#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/flaggrid-smoke.XXXXXX")"
ADMIN_COOKIE="$TMP_DIR/admin.cookie"
PLAYER_COOKIE="$TMP_DIR/player.cookie"
LAST_BODY_FILE=""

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

  local status
  status="$(curl "${args[@]}" "$BASE_URL$path")"
  LAST_BODY_FILE="$output_file"
  echo "$status"
}

expect_status() {
  local actual="$1"
  local expected="$2"
  local context="$3"
  if [[ "$actual" != "$expected" ]]; then
    echo "[$context] expected HTTP $expected but got $actual" >&2
    cat "$LAST_BODY_FILE" >&2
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

  local status run_id competition_slug challenge_slug team_name
  run_id="$(random_slug)"
  competition_slug="smoke-$run_id"
  challenge_slug="challenge-$run_id"
  team_name="team-$run_id"

  status="$(request GET /api/v1/health)"
  expect_status "$status" "200" "health"
  [[ "$(json_field status)" == "UP" ]] || {
    echo "[health] expected status=UP" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }

  status="$(request POST /api/v1/auth/login "$ADMIN_COOKIE" "{\"username\":\"admin\",\"password\":\"admin123!\"}")"
  expect_status "$status" "200" "admin login"

  status="$(request POST /api/v1/auth/login "$PLAYER_COOKIE" "{\"username\":\"player\",\"password\":\"player123!\"}")"
  expect_status "$status" "200" "player login"

  status="$(request POST /api/v1/competitions "$ADMIN_COOKIE" "{\"slug\":\"$competition_slug\",\"title\":\"Smoke $run_id\",\"mode\":\"JEOPARDY\"}")"
  expect_status "$status" "201" "competition create"
  local competition_id
  competition_id="$(json_field id)"

  status="$(request POST "/api/v1/competitions/$competition_id/challenges" "$ADMIN_COOKIE" "{\"slug\":\"$challenge_slug\",\"title\":\"Smoke Challenge\",\"category\":\"misc\",\"bodyMarkdown\":\"Solve me\",\"score\":100,\"flag\":\"FLAG{$run_id}\"}")"
  expect_status "$status" "201" "challenge create"
  local challenge_id
  challenge_id="$(json_field id)"

  status="$(request POST "/api/v1/competitions/$competition_id/transitions" "$ADMIN_COOKIE" '{"targetStatus":"READY"}')"
  expect_status "$status" "200" "competition ready"

  status="$(request POST "/api/v1/competitions/$competition_id/transitions" "$ADMIN_COOKIE" '{"targetStatus":"RUNNING"}')"
  expect_status "$status" "200" "competition running"

  status="$(request POST "/api/v1/competitions/$competition_id/challenges/$challenge_id/transitions" "$ADMIN_COOKIE" '{"targetStatus":"OPEN"}')"
  expect_status "$status" "200" "challenge open"

  status="$(request POST "/api/v1/competitions/$competition_id/teams" "$PLAYER_COOKIE" "{\"name\":\"$team_name\"}")"
  expect_status "$status" "201" "team create"
  local team_id
  team_id="$(json_field id)"

  status="$(request POST "/api/v1/competitions/$competition_id/challenges/$challenge_id/submissions" "$PLAYER_COOKIE" "{\"flag\":\"FLAG{$run_id}\"}")"
  expect_status "$status" "200" "flag submit"
  [[ "$(json_field correct)" == "true" ]] || {
    echo "[flag submit] expected correct=true" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  }

  status="$(request GET "/api/v1/competitions/$competition_id/leaderboard" "$PLAYER_COOKIE")"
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
