#!/usr/bin/env bash
# ==============================================================================
# CivicVote — Review 1 Live Demonstration (Architecture, Design & Implementation)
# Walks through the 5 Review-1 rubric rows against the RUNNING system via the
# API Gateway. Start everything first with ./start-all.sh
#
#   ./demo.sh                 run the demo
#   DEMO_TAMPER=1 ./demo.sh   also tamper with a vote in PostgreSQL and show the
#                             audit ledger detecting it (needs psql; reverts after)
# ==============================================================================

set -u

GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
EUREKA_URL="${EUREKA_URL:-http://localhost:8761}"
ADMIN_EMAIL="${ADMIN_EMAIL:-admin@civicvote.edu}"          # bootstrap admin (auth-service application.yml)
ADMIN_PASSWORD="${ADMIN_PASSWORD:-AdminPass123!}"
DB_HOST="${DB_HOST:-localhost}"; DB_PORT="${DB_PORT:-5433}"; DB_USERNAME="${DB_USERNAME:-postgres}"

GREEN='\033[0;32m'; RED='\033[0;31m'; YELLOW='\033[1;33m'; BLUE='\033[0;34m'; CYAN='\033[0;36m'; BOLD='\033[1m'; NC='\033[0m'
pass_count=0; fail_count=0

print_header() {
  echo -e "\n${BLUE}${BOLD}======================================================================${NC}"
  echo -e "${CYAN}${BOLD}  $1${NC}"
  echo -e "${BLUE}${BOLD}======================================================================${NC}"
}

# call METHOD PATH [TOKEN] [JSON_BODY] [EXTRA_HEADER]  -> sets BODY and CODE
call() {
  local args=(-s -w "\n%{http_code}" -X "$1" "$GATEWAY_URL$2")
  [ -n "${3:-}" ] && args+=(-H "Authorization: Bearer $3")
  [ -n "${4:-}" ] && args+=(-H "Content-Type: application/json" -d "$4")
  [ -n "${5:-}" ] && args+=(-H "$5")
  local resp; resp=$(curl "${args[@]}")
  BODY=$(echo "$resp" | sed '$d'); CODE=$(echo "$resp" | tail -n 1)
}

# jget data.token  <<< json   (dot path into the ApiResponse envelope)
jget() {
  python3 -c "
import sys, json
try:
    d = json.load(sys.stdin)
    for k in sys.argv[1].split('.'):
        d = d[int(k)] if isinstance(d, list) else (d or {}).get(k)
    print('' if d is None else d)
except Exception:
    print('')" "$1"
}

check() { # name expected_code
  local msg; msg=$(echo "$BODY" | jget message)
  if [ "$CODE" = "$2" ]; then
    echo -e "  [${GREEN}PASS${NC}] $1 -> HTTP $CODE ${CYAN}${msg}${NC}"
    pass_count=$((pass_count + 1))
  else
    echo -e "  [${RED}FAIL${NC}] $1 -> expected $2, got $CODE"
    echo -e "         ${RED}${BODY}${NC}"
    fail_count=$((fail_count + 1))
  fi
}

if ! nc -z 127.0.0.1 8080 2>/dev/null; then
  echo -e "${RED}API Gateway is not running on 8080. Start the platform with ./start-all.sh${NC}"; exit 1
fi

TS=$(date +%s)
START=$(python3 -c "import datetime as d; print((d.datetime.now()-d.timedelta(minutes=5)).strftime('%Y-%m-%dT%H:%M:%S'))")
END=$(python3 -c "import datetime as d; print((d.datetime.now()+d.timedelta(days=7)).strftime('%Y-%m-%dT%H:%M:%S'))")
FUTURE_START=$(python3 -c "import datetime as d; print((d.datetime.now()+d.timedelta(days=10)).strftime('%Y-%m-%dT%H:%M:%S'))")
FUTURE_END=$(python3 -c "import datetime as d; print((d.datetime.now()+d.timedelta(days=12)).strftime('%Y-%m-%dT%H:%M:%S'))")

# ==============================================================================
print_header "RUBRIC 1 — Microservices Design & Service Discovery (Eureka)"
# ==============================================================================
APPS=$(curl -s -H "Accept: application/json" "$EUREKA_URL/eureka/apps")
for svc in API-GATEWAY AUTH-SERVICE ELECTION-SERVICE VOTING-SERVICE RESULT-SERVICE; do
  STATUS=$(echo "$APPS" | python3 -c "
import sys, json
apps = json.load(sys.stdin)['applications']['application']
for a in apps:
    if a['name'] == '$svc':
        inst = a['instance'] if isinstance(a['instance'], list) else [a['instance']]
        print(', '.join(i['instanceId'] + '=' + i['status'] for i in inst)); break
" 2>/dev/null)
  if echo "$STATUS" | grep -q "UP"; then
    echo -e "  [${GREEN}PASS${NC}] $svc registered in Eureka: $STATUS"; pass_count=$((pass_count + 1))
  else
    echo -e "  [${RED}FAIL${NC}] $svc not UP in Eureka"; fail_count=$((fail_count + 1))
  fi
done
GW_HEALTH=$(curl -s "$GATEWAY_URL/actuator/health" | jget status)
echo -e "  Gateway health: ${CYAN}${GW_HEALTH}${NC}   (services report /actuator/health incl. DB to Eureka)"

# ==============================================================================
print_header "RUBRIC 3 — Security: JWT, BCrypt, role-based authorization"
# ==============================================================================
call POST /auth/register "" "{\"username\":\"hacker_$TS\",\"email\":\"hacker_$TS@civicvote.edu\",\"password\":\"Hacker123!\",\"role\":\"ADMIN\"}"
check "[Privilege escalation blocked] self-register as ADMIN" 403

call POST /auth/login "" "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}"
check "Login as bootstrap ADMIN" 200
ADMIN_TOKEN=$(echo "$BODY" | jget data.token)

call POST /auth/register "" "{\"username\":\"alice_$TS\",\"email\":\"alice_$TS@civicvote.edu\",\"password\":\"VoterPass123!\"}"
check "Register voter Alice (201 Created)" 201
ALICE_TOKEN=$(echo "$BODY" | jget data.token); ALICE_ID=$(echo "$BODY" | jget data.userId)

call POST /auth/register "" "{\"username\":\"bob_$TS\",\"email\":\"bob_$TS@civicvote.edu\",\"password\":\"VoterPass123!\"}"
check "Register voter Bob" 201
BOB_TOKEN=$(echo "$BODY" | jget data.token)

call POST /auth/login "" "{\"email\":\"alice_$TS@civicvote.edu\",\"password\":\"WrongPass999\"}"
check "Wrong password -> 401 (generic message)" 401

call GET /elections
check "No token -> 401 at the gateway" 401

call GET /elections "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiQURNSU4ifQ.forged"
check "Forged JWT -> 401" 401

call POST /elections "$ALICE_TOKEN" "{\"title\":\"Hack $TS\",\"startDate\":\"$START\",\"endDate\":\"$END\"}"
check "VOTER creating an election -> 403" 403

call POST /elections "$ALICE_TOKEN" "{\"title\":\"Hack2 $TS\",\"startDate\":\"$START\",\"endDate\":\"$END\"}" "X-User-Role: ADMIN"
check "[Header spoofing blocked] VOTER + forged 'X-User-Role: ADMIN' -> 403" 403

call POST /results/vote "$ADMIN_TOKEN" '{"electionId":1,"candidateId":1}'
check "[Ballot stuffing blocked] internal /results/vote from outside -> 403" 403

call GET /users "$ALICE_TOKEN"
check "VOTER listing users -> 403" 403

call GET "/users/$ALICE_ID" "$ALICE_TOKEN"
check "VOTER reading OWN profile -> 200" 200

call GET /users "$ADMIN_TOKEN"
check "ADMIN listing users (paged) -> 200" 200

# ==============================================================================
print_header "RUBRIC 2 — REST API: methods, status codes, validation, envelope"
# ==============================================================================
call POST /elections "$ADMIN_TOKEN" "{\"title\":\"\",\"startDate\":\"$END\",\"endDate\":\"$START\"}"
check "Invalid body -> 400 with field errors $(echo "$BODY" | jget errors)" 400

call POST /elections "$ADMIN_TOKEN" '{"title": broken json'
check "Malformed JSON -> 400" 400

call GET /elections/abc "$ADMIN_TOKEN"
check "Non-numeric id -> 400" 400

call GET /elections/999999 "$ADMIN_TOKEN"
check "Unknown election -> 404" 404

call POST /elections "$ADMIN_TOKEN" "{\"title\":\"Student Council $TS\",\"description\":\"Annual election\",\"startDate\":\"$START\",\"endDate\":\"$END\"}"
check "ADMIN creates ACTIVE election -> 201 (+Location)" 201
EID=$(echo "$BODY" | jget data.electionId)

call POST /elections "$ADMIN_TOKEN" "{\"title\":\"Student Council $TS\",\"startDate\":\"$START\",\"endDate\":\"$END\"}"
check "Duplicate title -> 409 Conflict" 409

call PATCH "/elections/$EID" "$ADMIN_TOKEN" '{"description":"Updated via PATCH (partial update)"}'
check "PATCH partial update -> 200" 200

call POST "/elections/$EID/candidates" "$ADMIN_TOKEN" '{"candidateName":"Alice Tech Party","description":"Digital campus"}'
check "Add candidate 1 -> 201" 201
C1=$(echo "$BODY" | jget data.candidateId)
call POST "/elections/$EID/candidates" "$ADMIN_TOKEN" '{"candidateName":"Bob Green Guild","description":"Green campus"}'
check "Add candidate 2 -> 201" 201
C2=$(echo "$BODY" | jget data.candidateId)
call POST "/elections/$EID/candidates" "$ADMIN_TOKEN" '{"candidateName":"alice tech party"}'
check "Duplicate candidate name (case-insensitive) -> 409" 409

call DELETE "/elections/$EID/candidates/$C2" "$ADMIN_TOKEN"
check "Remove candidate while ACTIVE -> 409 (tamper-resistance)" 409

call POST /elections "$ADMIN_TOKEN" "{\"title\":\"Future Poll $TS\",\"startDate\":\"$FUTURE_START\",\"endDate\":\"$FUTURE_END\"}"
check "Create UPCOMING election" 201
FID=$(echo "$BODY" | jget data.electionId)
call DELETE "/elections/$FID" "$ADMIN_TOKEN"
check "DELETE upcoming election -> 204 No Content" 204

call GET "/elections?status=ACTIVE&page=0&size=5&sort=id,desc" "$ALICE_TOKEN"
check "Paged + filtered list (total=$(echo "$BODY" | jget data.totalElements))" 200

# ==============================================================================
print_header "RUBRIC 4 — Database: CRUD, constraints, transactions, audit ledger"
# ==============================================================================
call POST /votes "$ALICE_TOKEN" "{\"electionId\":$EID,\"candidateId\":99999}"
check "Vote for candidate not in election -> 422" 422

call POST /votes "$ADMIN_TOKEN" "{\"electionId\":$EID,\"candidateId\":$C1}"
check "ADMIN trying to vote -> 403 (separation of duties)" 403

call POST /votes "$ALICE_TOKEN" "{\"electionId\":$EID,\"candidateId\":$C1}" "X-User-Id: 1"
check "Alice votes (forged X-User-Id ignored) -> 201, receipt=$(echo "$BODY" | jget data.receipt | cut -c1-16)…" 201

call POST /votes "$ALICE_TOKEN" "{\"electionId\":$EID,\"candidateId\":$C2}"
check "Alice votes again -> 409 (one voter, one vote)" 409

call POST /votes "$BOB_TOKEN" "{\"electionId\":$EID,\"candidateId\":$C1}"
check "Bob votes -> 201" 201

call GET "/votes/status/$EID" "$BOB_TOKEN"
check "Vote status (hasVoted=$(echo "$BODY" | jget data.hasVoted))" 200

call GET "/results/$EID" "$ALICE_TOKEN"
check "VOTER results while ACTIVE -> 403 (published after close)" 403

call GET "/results/$EID/summary" "$ADMIN_TOKEN"
check "ADMIN live summary (total=$(echo "$BODY" | jget data.totalVotes), atomic upsert tally)" 200

call GET "/votes/audit/$EID" "$ADMIN_TOKEN"
check "Audit hash-chain ledger: $(echo "$BODY" | jget data.message)" 200

if [ "${DEMO_TAMPER:-0}" = "1" ] && command -v psql >/dev/null; then
  echo -e "\n  ${YELLOW}Tampering: changing Alice's ballot directly in PostgreSQL...${NC}"
  VID=$(PGPASSWORD="${DB_PASSWORD:-postgres}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d civicvote_voting -tAc \
        "SELECT id FROM votes WHERE election_id=$EID ORDER BY id LIMIT 1")
  PGPASSWORD="${DB_PASSWORD:-postgres}" psql -q -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d civicvote_voting -c \
        "UPDATE votes SET candidate_id=$C2 WHERE id=$VID"
  call GET "/votes/audit/$EID" "$ADMIN_TOKEN"
  echo -e "  [${YELLOW}AUDIT${NC}] chainValid=$(echo "$BODY" | jget data.chainValid) — $(echo "$BODY" | jget data.message)"
  PGPASSWORD="${DB_PASSWORD:-postgres}" psql -q -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d civicvote_voting -c \
        "UPDATE votes SET candidate_id=$C1 WHERE id=$VID"
  call GET "/votes/audit/$EID" "$ADMIN_TOKEN"
  echo -e "  [${GREEN}AUDIT${NC}] after revert: $(echo "$BODY" | jget data.message)"
fi

# ==============================================================================
print_header "REVIEW 2 — JWT lifecycle, gateway resilience, load balancing"
# ==============================================================================
call POST /auth/login "" "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}"
REFRESH=$(echo "$BODY" | jget data.refreshToken); ACCESS=$(echo "$BODY" | jget data.token)
check "Login returns access + refresh tokens (refresh lifetime $(echo "$BODY" | jget data.refreshExpiresInMs) ms)" 200

call POST /auth/refresh "" "{\"refreshToken\":\"$REFRESH\"}"
check "POST /auth/refresh rotates the token pair" 200

call GET /elections "$REFRESH"
check "Refresh token used as access token -> 401 code=$(echo "$BODY" | jget code)" 401

call GET /elections ""
check "No token -> 401 code=$(echo "$BODY" | jget code)" 401

SEEN=""
for i in 1 2 3 4 5 6; do
  S=$(curl -s -o /dev/null -D - -H "Authorization: Bearer $ACCESS" "$GATEWAY_URL/elections?size=1" | grep -i '^X-Served-By' | tr -d '\r' | cut -d' ' -f2)
  SEEN="$SEEN $S"
done
echo -e "  [${CYAN}INFO${NC}] Load balancing — X-Served-By over 6 requests:${SEEN}"
echo -e "         (start a 2nd instance with ${YELLOW}./service.sh start election-service 8092${NC} to see round-robin)"

# ==============================================================================
print_header "SUMMARY"
# ==============================================================================
echo -e "  Checks passed : ${GREEN}${BOLD}${pass_count}${NC}"
echo -e "  Checks failed : ${RED}${BOLD}${fail_count}${NC}"
echo -e "  Every response above uses the same envelope: {success,status,message,data|errors,path,timestamp}"
echo -e "  Each request is traceable across services by its X-Correlation-Id header (see logs/)."
[ "$fail_count" -eq 0 ]
