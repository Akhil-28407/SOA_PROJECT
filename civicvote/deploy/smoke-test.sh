#!/usr/bin/env bash
# ==============================================================================
# Verify a deployment from your laptop:
#   ./smoke-test.sh https://civicvote-xxxx.centralindia.cloudapp.azure.com <admin-password>
# ==============================================================================
set -u
URL="${1:?usage: $0 <base-url> <admin-password>}"; PASS="${2:?admin password (terraform output -raw admin_password)}"
URL="${URL%/}"; ok=0; bad=0
check() { if [ "$2" = "$3" ]; then echo "  [PASS] $1 ($3)"; ok=$((ok+1)); else echo "  [FAIL] $1 (expected $2, got $3)"; bad=$((bad+1)); fi; }

echo "Smoke-testing $URL"
check "HTTPS landing page"            200 "$(curl -s -o /dev/null -w '%{http_code}' "$URL/")"
check "SPA deep link /login"          200 "$(curl -s -o /dev/null -w '%{http_code}' "$URL/login")"
UP=$(curl -s "$URL/system/services" | python3 -c "import sys,json
d=json.load(sys.stdin)['data']; print(sum(1 for s in d if any(i['health']=='UP' for i in s['instances'])))" 2>/dev/null)
check "Services UP in Eureka"         5 "${UP:-0}"
LOGIN=$(curl -s -X POST "$URL/auth/login" -H 'Content-Type: application/json' -d "{\"email\":\"admin@civicvote.edu\",\"password\":\"$PASS\"}")
TOKEN=$(echo "$LOGIN" | python3 -c "import sys,json; print(json.load(sys.stdin)['data']['token'])" 2>/dev/null)
check "Admin login issues a JWT"      yes "$([ -n "$TOKEN" ] && echo yes || echo no)"
check "Protected API with token"      200 "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TOKEN" "$URL/elections?size=1")"
check "Protected API without token"   401 "$(curl -s -o /dev/null -w '%{http_code}' "$URL/elections")"
check "Internal endpoint blocked"     403 "$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{}' "$URL/results/vote")"
check "HTTP redirects to HTTPS"       308 "$(curl -s -o /dev/null -w '%{http_code}' "${URL/https:/http:}/")"
echo "Passed $ok, failed $bad"
[ "$bad" -eq 0 ]
