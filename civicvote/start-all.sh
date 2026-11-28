#!/usr/bin/env bash
# ==============================================================================
# CivicVote — start the whole platform (safe to run again, e.g. after a reboot)
#   1. starts the private PostgreSQL (./dev-db.sh) if the database port is closed
#   2. builds the jars if they are missing
#   3. starts Eureka -> Auth -> Election -> Voting -> Result -> Gateway,
#      skipping any service that is already running
#   4. if a service dies on startup, prints the real error from its log
#   5. restarts our own services that hold their port but no longer answer HTTP
# Tip: run ./stop-all.sh BEFORE rebuilding with mvn — a running JVM breaks when its jar is replaced.
# ==============================================================================
set -u
PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"
LOG_DIR="$PROJECT_DIR/logs"; PID_DIR="$PROJECT_DIR/pids"
mkdir -p "$LOG_DIR" "$PID_DIR"

export DB_PORT="${DB_PORT:-5433}" DB_HOST="${DB_HOST:-localhost}" DB_USERNAME="${DB_USERNAME:-postgres}" \
       DB_PASSWORD="${DB_PASSWORD:-postgres}" EUREKA_HOST="${EUREKA_HOST:-localhost}"

JAVA_CMD="java"; [ -x /opt/homebrew/opt/openjdk/bin/java ] && JAVA_CMD=/opt/homebrew/opt/openjdk/bin/java
command -v "$JAVA_CMD" >/dev/null || { echo "Java not found. Install a JDK 17+ first."; exit 1; }

GREEN='\033[0;32m'; RED='\033[0;31m'; YELLOW='\033[1;33m'; NC='\033[0m'
SERVICES=("eureka-server:8761" "auth-service:8081" "election-service:8082" "voting-service:8083" "result-service:8084" "api-gateway:8080")

echo "==================================================================="
echo "  CivicVote — starting the microservice platform"
echo "==================================================================="

# ---- 1. database ------------------------------------------------------------
if nc -z 127.0.0.1 "$DB_PORT" 2>/dev/null || [ "$DB_HOST" != "localhost" ]; then
  echo -e "[db]  PostgreSQL reachable on $DB_HOST:$DB_PORT ${GREEN}[OK]${NC}"
else
  echo -e "[db]  PostgreSQL is not running on port $DB_PORT ${YELLOW}— starting it with ./dev-db.sh${NC}"
  ./dev-db.sh start || { echo -e "${RED}Could not start the database. See .pgdata/server.log${NC}"; exit 1; }
fi

# ---- 2. jars ----------------------------------------------------------------
missing=0
for entry in "${SERVICES[@]}"; do svc=${entry%%:*}; [ -f "$svc/target/$svc-1.0.0.jar" ] || missing=1; done
if [ $missing -eq 1 ]; then
  echo "[build] jars missing — running: mvn -B -q clean package -DskipTests (about 1 minute)"
  mvn -B -q clean package -DskipTests || { echo -e "${RED}Build failed.${NC}"; exit 1; }
fi

# ---- 3. services ------------------------------------------------------------
start_service() {
  local svc=$1 port=$2 n=$3
  printf "[%s/6] %-17s :%s " "$n" "$svc" "$port"
  if nc -z 127.0.0.1 "$port" 2>/dev/null; then
    # an open port is not enough: the service must actually answer HTTP
    if [ "$(curl -s -m 4 -o /dev/null -w '%{http_code}' "http://localhost:$port/actuator/health")" != "000" ]; then
      echo -e "${GREEN}[already running]${NC}"; return 0
    fi
    local old; old=$(lsof -ti tcp:"$port" -sTCP:LISTEN 2>/dev/null | head -1)
    if ps -p "$old" -o command= 2>/dev/null | grep -q "$svc-1.0.0.jar"; then
      printf "${YELLOW}[frozen (e.g. its jar was rebuilt while running) — restarting]${NC} "
      kill "$old" 2>/dev/null; sleep 3; kill -9 "$old" 2>/dev/null
    else
      echo -e "${RED}[port $port is used by another program (PID $old) — free it and retry]${NC}"; return 1
    fi
  fi
  nohup "$JAVA_CMD" -jar "$svc/target/$svc-1.0.0.jar" > "$LOG_DIR/$svc.log" 2>&1 &
  local pid=$!
  echo "$pid" > "$PID_DIR/$svc.pid"
  for _ in $(seq 1 90); do
    if nc -z 127.0.0.1 "$port" 2>/dev/null; then echo -e "${GREEN}[ONLINE]${NC}"; return 0; fi
    if ! kill -0 "$pid" 2>/dev/null; then
      echo -e "${RED}[CRASHED]${NC}"
      echo "------ last error in logs/$svc.log ------"
      grep -E "Caused by|APPLICATION FAILED|Description:|Action:|ERROR" "$LOG_DIR/$svc.log" | tail -5
      echo "-----------------------------------------"
      return 1
    fi
    printf "."; sleep 1
  done
  echo -e "${RED}[not up after 90s — see logs/$svc.log]${NC}"; return 1
}

n=1
for entry in "${SERVICES[@]}"; do
  start_service "${entry%%:*}" "${entry##*:}" "$n" || { echo -e "${RED}Startup stopped. Fix the error above, then run ./start-all.sh again.${NC}"; exit 1; }
  n=$((n + 1))
done

printf "Waiting for all services to register in Eureka"
for _ in $(seq 1 40); do
  up=$(curl -s -H 'Accept: application/json' http://localhost:8761/eureka/apps | grep -o '"status":"UP"' | wc -l | tr -d ' ')
  [ "${up:-0}" -ge 5 ] && break; printf "."; sleep 1
done
echo -e " ${GREEN}[$up instances UP]${NC}"

echo "==================================================================="
echo -e "  ${GREEN}CivicVote is running.${NC}  Open http://localhost:8080"
echo "  Eureka dashboard : http://localhost:8761"
echo "  Live demo        : ./demo.sh        Stop everything: ./stop-all.sh"
echo "==================================================================="
