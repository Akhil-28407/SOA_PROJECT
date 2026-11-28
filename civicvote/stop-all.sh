#!/usr/bin/env bash
# ==============================================================================
# CivicVote — stop every service (including extra instances).
# Only kills processes that really are CivicVote jars: after a reboot, old PID
# files can point at unrelated programs, so each PID is checked before killing.
#   ./stop-all.sh          stop services (database keeps running)
#   ./stop-all.sh --db     also stop the private PostgreSQL
# ==============================================================================
PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"
echo "Stopping CivicVote services..."

is_ours() { ps -p "$1" -o command= 2>/dev/null | grep -qE '(eureka-server|api-gateway|auth-service|election-service|voting-service|result-service)-1\.0\.0\.jar'; }

for pidfile in pids/*.pid; do
  [ -f "$pidfile" ] || continue
  pid=$(cat "$pidfile"); name=$(basename "$pidfile" .pid)
  if is_ours "$pid"; then echo "  - $name (PID $pid)"; kill "$pid" 2>/dev/null; fi
  rm -f "$pidfile"
done

# Fallback: CivicVote jars still listening on known ports (started some other way)
for port in 8080 8081 8082 8083 8084 8761 8092 8093 8094; do
  for pid in $(lsof -ti tcp:"$port" -sTCP:LISTEN 2>/dev/null); do
    if is_ours "$pid"; then echo "  - port $port (PID $pid)"; kill "$pid" 2>/dev/null; fi
  done
done

sleep 2
for port in 8080 8081 8082 8083 8084 8761; do
  for pid in $(lsof -ti tcp:"$port" -sTCP:LISTEN 2>/dev/null); do is_ours "$pid" && kill -9 "$pid" 2>/dev/null; done
done

[ "${1:-}" = "--db" ] && ./dev-db.sh stop
echo "All CivicVote services stopped."
