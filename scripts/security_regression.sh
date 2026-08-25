#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/flaggrid-security.XXXXXX")"
ADMIN_COOKIE="$TMP_DIR/admin.cookie"
AUTHOR_COOKIE="$TMP_DIR/author.cookie"
OPERATOR_COOKIE="$TMP_DIR/operator.cookie"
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
  ./scripts/security_regression.sh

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

assert_json_value() {
  local expr="$1"
  local expected="$2"
  local context="$3"
  local actual
  actual="$(json_field "$expr")"
  if [[ "$actual" != "$expected" ]]; then
    echo "[$context] expected $expr=$expected but got $actual" >&2
    cat "$LAST_BODY_FILE" >&2
    exit 1
  fi
}

assert_json_contains() {
  local expr="$1"
  local expected="$2"
  local context="$3"
  python3 - "$LAST_BODY_FILE" "$expr" "$expected" "$context" <<'PY'
import json
import sys

with open(sys.argv[1], "r", encoding="utf-8") as fh:
    data = json.load(fh)

path = sys.argv[2].split(".")
needle = sys.argv[3]
context = sys.argv[4]

cur = data
for part in path:
    if part.isdigit():
        cur = cur[int(part)]
    else:
        cur = cur[part]

if isinstance(cur, list):
    haystack = " ".join(str(item) for item in cur)
elif isinstance(cur, dict):
    haystack = json.dumps(cur, ensure_ascii=False)
else:
    haystack = str(cur)

if needle not in haystack:
    print(f"[{context}] expected to find {needle!r} in {path!r}", file=sys.stderr)
    print(json.dumps(data, ensure_ascii=False), file=sys.stderr)
    raise SystemExit(1)
PY
}

assert_any_action() {
  local action="$1"
  local context="$2"
  python3 - "$LAST_BODY_FILE" "$action" "$context" <<'PY'
import json
import sys

with open(sys.argv[1], "r", encoding="utf-8") as fh:
    data = json.load(fh)

action = sys.argv[2]
context = sys.argv[3]
items = data.get("items", [])
if not any(item.get("action") == action for item in items):
    print(f"[{context}] expected action {action!r} in audit log", file=sys.stderr)
    print(json.dumps(data, ensure_ascii=False), file=sys.stderr)
    raise SystemExit(1)
PY
}

random_slug() {
  python3 - <<'PY'
import uuid
print(uuid.uuid4().hex[:8])
PY
}

login_user() {
  local username="$1"
  local password="$2"
  local cookie_file="$3"
  request POST /api/v1/auth/login "$cookie_file" "{\"username\":\"$username\",\"password\":\"$password\"}"
  expect_status "$LAST_STATUS" "200" "$username login"
}

main() {
  if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
  fi

  require_command curl
  require_command python3

  echo "Security regression target: $BASE_URL"

  local health_attempt=1
  while [[ $health_attempt -le 20 ]]; do
    request GET /api/v1/health
    if [[ "$LAST_STATUS" == "200" ]]; then
      break
    fi
    sleep 1
    health_attempt=$((health_attempt + 1))
  done

  expect_status "$LAST_STATUS" "200" "health"
  assert_json_value status UP "health"

  local run_id competition_slug challenge_slug team_name
  run_id="$(random_slug)"
  competition_slug="security-$run_id"
  challenge_slug="draft-$run_id"
  team_name="security-team-$run_id"

  login_user admin admin123! "$ADMIN_COOKIE"
  login_user author author123! "$AUTHOR_COOKIE"
  login_user operator operator123! "$OPERATOR_COOKIE"
  login_user player player123! "$PLAYER_COOKIE"

  request POST /api/v1/competitions "$PLAYER_COOKIE" "{\"slug\":\"blocked-$run_id\",\"title\":\"Blocked $run_id\",\"mode\":\"JEOPARDY\"}"
  expect_status "$LAST_STATUS" "403" "player blocked from competition create"
  assert_json_value code AUTH-003 "player blocked from competition create"

  request POST /api/v1/competitions "$ADMIN_COOKIE" "{\"slug\":\"$competition_slug\",\"title\":\"Security $run_id\",\"mode\":\"JEOPARDY\"}"
  expect_status "$LAST_STATUS" "201" "admin competition create"
  local competition_id
  competition_id="$(json_field id)"

  request POST "/api/v1/competitions/$competition_id/challenges" "$AUTHOR_COOKIE" "{\"slug\":\"$challenge_slug\",\"title\":\"Security Draft $run_id\",\"category\":\"misc\",\"bodyMarkdown\":\"draft body\",\"score\":50,\"flag\":\"FLAG{$run_id}\"}"
  expect_status "$LAST_STATUS" "201" "author challenge create"
  assert_json_value status DRAFT "author challenge create"
  local challenge_id
  challenge_id="$(json_field id)"

  request POST "/api/v1/competitions/$competition_id/transitions" "$AUTHOR_COOKIE" '{"targetStatus":"READY"}'
  expect_status "$LAST_STATUS" "403" "author blocked from competition transition"
  assert_json_value code AUTH-003 "author blocked from competition transition"

  request POST "/api/v1/admin/score-adjustments" "$AUTHOR_COOKIE" "{\"competitionId\":$competition_id,\"teamId\":1,\"points\":5,\"reason\":\"blocked\"}" "a0ce10ed-7888-434a-bff7-bb6878187d6c"
  expect_status "$LAST_STATUS" "403" "author blocked from score adjustment"
  assert_json_value code AUTH-003 "author blocked from score adjustment"

  request POST "/api/v1/competitions/$competition_id/challenges/$challenge_id/transitions" "$AUTHOR_COOKIE" '{"targetStatus":"OPEN"}'
  expect_status "$LAST_STATUS" "200" "author challenge open"

  request POST "/api/v1/competitions/$competition_id/transitions" "$OPERATOR_COOKIE" '{"targetStatus":"READY"}'
  expect_status "$LAST_STATUS" "200" "operator competition ready"

  request POST "/api/v1/competitions/$competition_id/transitions" "$OPERATOR_COOKIE" '{"targetStatus":"RUNNING"}'
  expect_status "$LAST_STATUS" "200" "operator competition running"

  request POST "/api/v1/competitions/$competition_id/announcements" "$OPERATOR_COOKIE" "{\"title\":\"Security Notice $run_id\",\"bodyMarkdown\":\"ops\"}"
  expect_status "$LAST_STATUS" "201" "operator announcement create"
  assert_json_value authorUsername operator "operator announcement create"

  request GET "/api/v1/admin/competitions/$competition_id/overview" "$OPERATOR_COOKIE"
  expect_status "$LAST_STATUS" "200" "operator overview read"
  assert_json_value competition.slug "$competition_slug" "operator overview read"

  request GET "/api/v1/admin/competitions/$competition_id/export" "$OPERATOR_COOKIE"
  expect_status "$LAST_STATUS" "403" "operator blocked from export"
  assert_json_value code AUTH-003 "operator blocked from export"

  request POST "/api/v1/competitions/$competition_id/teams" "$PLAYER_COOKIE" "{\"name\":\"$team_name\"}"
  expect_status "$LAST_STATUS" "201" "player team create"
  local team_id
  team_id="$(json_field id)"

  request POST "/api/v1/competitions/$competition_id/challenges/$challenge_id/submissions" "$PLAYER_COOKIE" "{\"teamId\":$team_id,\"flag\":\"FLAG{$run_id}\"}" "not-a-uuid"
  expect_status "$LAST_STATUS" "400" "invalid idempotency key rejected"
  assert_json_value code SUBMISSION-400 "invalid idempotency key rejected"

  request POST "/api/v1/admin/score-adjustments" "$OPERATOR_COOKIE" "{\"competitionId\":$competition_id,\"teamId\":$team_id,\"points\":15,\"reason\":\"security bonus\"}" "5ff8247e-6d5b-4aa6-b883-cceb08fcb648"
  expect_status "$LAST_STATUS" "200" "operator score adjustment"
  assert_json_value totalScore 15 "operator score adjustment"

  request GET "/api/v1/competitions/$competition_id/leaderboard?adminView=true" "$PLAYER_COOKIE"
  expect_status "$LAST_STATUS" "403" "player blocked from admin leaderboard"
  assert_json_value code AUTH-003 "player blocked from admin leaderboard"

  request GET /api/v1/admin/audit-logs "$PLAYER_COOKIE"
  expect_status "$LAST_STATUS" "403" "player blocked from audit log"
  assert_json_value code AUTH-003 "player blocked from audit log"

  request GET /api/v1/admin/audit-logs "$OPERATOR_COOKIE"
  expect_status "$LAST_STATUS" "200" "operator audit log read"
  assert_any_action announcement.create "operator audit log read"
  assert_any_action score.adjust "operator audit log read"

  echo "Security regression passed"
  echo "competition_id=$competition_id"
  echo "challenge_id=$challenge_id"
  echo "team_id=$team_id"
}

main "$@"
