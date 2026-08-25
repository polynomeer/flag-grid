#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/flaggrid-load.XXXXXX")"
ADMIN_COOKIE="$TMP_DIR/admin.cookie"
PLAYER_COOKIE="$TMP_DIR/player.cookie"
PLAYER2_COOKIE="$TMP_DIR/player2.cookie"
LAST_BODY_FILE=""
LAST_STATUS=""
INCORRECT_REQUESTS="${INCORRECT_REQUESTS:-40}"
INCORRECT_CONCURRENCY="${INCORRECT_CONCURRENCY:-8}"
DUPLICATE_CORRECT_REQUESTS="${DUPLICATE_CORRECT_REQUESTS:-6}"
DUPLICATE_CORRECT_CONCURRENCY="${DUPLICATE_CORRECT_CONCURRENCY:-6}"

cleanup() {
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

usage() {
  cat <<EOF
Usage:
  ./scripts/load_submission_hot.sh

Environment:
  BASE_URL                       Backend base URL (default: http://localhost:8080)
  INCORRECT_REQUESTS             Wrong-flag burst request count (default: 40)
  INCORRECT_CONCURRENCY          Wrong-flag burst concurrency (default: 8)
  DUPLICATE_CORRECT_REQUESTS     Same-team correct race request count (default: 6)
  DUPLICATE_CORRECT_CONCURRENCY  Same-team correct race concurrency (default: 6)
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

wait_for_health() {
  local attempt=1
  while [[ $attempt -le 30 ]]; do
    request GET /api/v1/health
    if [[ "$LAST_STATUS" == "200" ]]; then
      return 0
    fi
    sleep 1
    attempt=$((attempt + 1))
  done

  echo "backend did not become healthy in time: $BASE_URL" >&2
  exit 1
}

login_user() {
  local username="$1"
  local password="$2"
  local cookie_file="$3"
  request POST /api/v1/auth/login "$cookie_file" "{\"username\":\"$username\",\"password\":\"$password\"}"
  expect_status "$LAST_STATUS" "200" "login $username"
}

seed_hot_challenge() {
  local run_id competition_slug challenge_slug
  run_id="$(random_slug)"
  competition_slug="load-$run_id"
  challenge_slug="hot-$run_id"

  login_user admin admin123! "$ADMIN_COOKIE"
  login_user player player123! "$PLAYER_COOKIE"
  login_user player2 player2123! "$PLAYER2_COOKIE"

  request POST /api/v1/competitions "$ADMIN_COOKIE" "{\"slug\":\"$competition_slug\",\"title\":\"Load $run_id\",\"mode\":\"JEOPARDY\"}"
  expect_status "$LAST_STATUS" "201" "competition create"
  COMPETITION_ID="$(json_field id)"

  request POST "/api/v1/competitions/$COMPETITION_ID/challenges" "$ADMIN_COOKIE" "{\"slug\":\"$challenge_slug\",\"title\":\"Hot Challenge $run_id\",\"category\":\"misc\",\"bodyMarkdown\":\"load probe\",\"score\":100,\"flag\":\"FLAG{$run_id}\"}"
  expect_status "$LAST_STATUS" "201" "challenge create"
  CHALLENGE_ID="$(json_field id)"
  FLAG_SECRET="FLAG{$run_id}"

  request POST "/api/v1/competitions/$COMPETITION_ID/transitions" "$ADMIN_COOKIE" '{"targetStatus":"READY"}'
  expect_status "$LAST_STATUS" "200" "competition ready"
  request POST "/api/v1/competitions/$COMPETITION_ID/transitions" "$ADMIN_COOKIE" '{"targetStatus":"RUNNING"}'
  expect_status "$LAST_STATUS" "200" "competition running"
  request POST "/api/v1/competitions/$COMPETITION_ID/challenges/$CHALLENGE_ID/transitions" "$ADMIN_COOKIE" '{"targetStatus":"OPEN"}'
  expect_status "$LAST_STATUS" "200" "challenge open"

  request POST "/api/v1/competitions/$COMPETITION_ID/teams" "$PLAYER_COOKIE" "{\"name\":\"alpha-$run_id\"}"
  expect_status "$LAST_STATUS" "201" "team alpha create"
  TEAM_ALPHA_ID="$(json_field id)"

  request POST "/api/v1/competitions/$COMPETITION_ID/teams" "$PLAYER2_COOKIE" "{\"name\":\"beta-$run_id\"}"
  expect_status "$LAST_STATUS" "201" "team beta create"
  TEAM_BETA_ID="$(json_field id)"
}

run_submission() {
  local output_file="$1"
  local request_label="$2"
  local cookie_file="$3"
  local team_id="$4"
  local flag_value="$5"
  local request_key="$6"
  local status total_time

  status="$(curl -sS \
    -X POST \
    -H "Content-Type: application/json" \
    -H "Idempotency-Key: $request_key" \
    -b "$cookie_file" \
    -o /dev/null \
    -w "%{http_code} %{time_total}" \
    "$BASE_URL/api/v1/competitions/$COMPETITION_ID/challenges/$CHALLENGE_ID/submissions" \
    -d "{\"teamId\":$team_id,\"flag\":\"$flag_value\"}")"
  total_time="$(printf '%s' "$status" | awk '{print $2}')"
  status="$(printf '%s' "$status" | awk '{print $1}')"
  printf '%s,%s,%s\n' "$request_label" "$status" "$total_time" >>"$output_file"
}

await_concurrency_slot() {
  local max_jobs="$1"
  while [[ "$(jobs -pr | wc -l | tr -d ' ')" -ge "$max_jobs" ]]; do
    sleep 0.05
  done
}

run_burst() {
  local output_file="$1"
  local request_count="$2"
  local concurrency="$3"
  local mode="$4"
  : >"$output_file"

  local index=1
  while [[ $index -le $request_count ]]; do
    await_concurrency_slot "$concurrency"

    local cookie_file team_id flag_value
    if [[ "$mode" == "incorrect" ]]; then
      if (( index % 2 == 0 )); then
        cookie_file="$PLAYER_COOKIE"
        team_id="$TEAM_ALPHA_ID"
      else
        cookie_file="$PLAYER2_COOKIE"
        team_id="$TEAM_BETA_ID"
      fi
      flag_value="FLAG{wrong-$index}"
    else
      cookie_file="$PLAYER_COOKIE"
      team_id="$TEAM_ALPHA_ID"
      flag_value="$FLAG_SECRET"
    fi

    run_submission "$output_file" "$index" "$cookie_file" "$team_id" "$flag_value" "$(uuidgen | tr '[:upper:]' '[:lower:]')" &
    index=$((index + 1))
  done

  wait
}

print_summary() {
  local label="$1"
  local output_file="$2"
  local count status_counts p50 p95 avg

  count="$(wc -l <"$output_file" | tr -d ' ')"
  status_counts="$(awk -F, '{count[$2]++} END {for (code in count) printf "%s=%s ", code, count[code]}' "$output_file" | xargs)"
  avg="$(awk -F, '{sum += $3} END {if (NR == 0) print "0.000"; else printf "%.3f", sum / NR}' "$output_file")"
  p50="$(awk -F, '{print $3}' "$output_file" | sort -n | awk 'BEGIN{target=0} {values[NR]=$1} END {if (NR == 0) print "0.000"; else {target = int((NR + 1) * 0.50); if (target < 1) target = 1; if (target > NR) target = NR; printf "%.3f", values[target]}}')"
  p95="$(awk -F, '{print $3}' "$output_file" | sort -n | awk 'BEGIN{target=0} {values[NR]=$1} END {if (NR == 0) print "0.000"; else {target = int((NR + 1) * 0.95); if (target < 1) target = 1; if (target > NR) target = NR; printf "%.3f", values[target]}}')"

  echo "[$label] requests=$count statuses=${status_counts:-none} avg=${avg}s p50=${p50}s p95=${p95}s"
}

verify_results() {
  local incorrect_file="$1"
  local duplicate_file="$2"
  local incorrect_bad duplicate_ok duplicate_conflict duplicate_bad

  incorrect_bad="$(awk -F, '$2 != "200" {count++} END {print count + 0}' "$incorrect_file")"
  duplicate_ok="$(awk -F, '$2 == "200" {count++} END {print count + 0}' "$duplicate_file")"
  duplicate_conflict="$(awk -F, '$2 == "409" {count++} END {print count + 0}' "$duplicate_file")"
  duplicate_bad="$(awk -F, '$2 != "200" && $2 != "409" {count++} END {print count + 0}' "$duplicate_file")"

  if [[ "$incorrect_bad" -ne 0 ]]; then
    echo "[incorrect burst] expected only HTTP 200, got unexpected statuses" >&2
    cat "$incorrect_file" >&2
    exit 1
  fi

  if [[ "$duplicate_ok" -ne 1 ]]; then
    echo "[duplicate correct burst] expected exactly one HTTP 200, got $duplicate_ok" >&2
    cat "$duplicate_file" >&2
    exit 1
  fi

  if [[ "$duplicate_conflict" -ne $((DUPLICATE_CORRECT_REQUESTS - 1)) ]]; then
    echo "[duplicate correct burst] expected $((DUPLICATE_CORRECT_REQUESTS - 1)) HTTP 409 responses, got $duplicate_conflict" >&2
    cat "$duplicate_file" >&2
    exit 1
  fi

  if [[ "$duplicate_bad" -ne 0 ]]; then
    echo "[duplicate correct burst] got unexpected statuses" >&2
    cat "$duplicate_file" >&2
    exit 1
  fi
}

print_leaderboard() {
  request GET "/api/v1/competitions/$COMPETITION_ID/leaderboard" "$PLAYER_COOKIE"
  expect_status "$LAST_STATUS" "200" "leaderboard"
  echo "[leaderboard] $(python3 - "$LAST_BODY_FILE" <<'PY'
import json
import sys

with open(sys.argv[1], "r", encoding="utf-8") as fh:
    items = json.load(fh)["items"]

parts = [f'{item["teamName"]}={item["totalScore"]}' for item in items]
print(" ".join(parts))
PY
)"
}

main() {
  if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
  fi

  require_command curl
  require_command python3
  require_command uuidgen

  echo "Load target: $BASE_URL"
  wait_for_health
  seed_hot_challenge

  local incorrect_file="$TMP_DIR/incorrect.csv"
  local duplicate_file="$TMP_DIR/duplicate.csv"

  echo "[phase] incorrect flag burst"
  run_burst "$incorrect_file" "$INCORRECT_REQUESTS" "$INCORRECT_CONCURRENCY" incorrect
  print_summary "incorrect burst" "$incorrect_file"

  echo "[phase] duplicate correct burst"
  run_burst "$duplicate_file" "$DUPLICATE_CORRECT_REQUESTS" "$DUPLICATE_CORRECT_CONCURRENCY" duplicate
  print_summary "duplicate correct burst" "$duplicate_file"

  verify_results "$incorrect_file" "$duplicate_file"
  print_leaderboard
  echo "Load scenario passed"
}

main "$@"
