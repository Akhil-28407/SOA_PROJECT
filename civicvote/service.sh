#!/usr/bin/env bash
# ==============================================================================
# Stop / start ONE microservice — for the live fault-tolerance demo.
#   ./service.sh stop result-service
#   ./service.sh start result-service
#   ./service.sh status
# ==============================================================================
cd "$(dirname "$0")"
export DB_PORT="${DB_PORT:-5433}" DB_HOST="${DB_HOST:-localhost}" DB_USERNAME="${DB_USERNAME:-postgres}" \
       DB_PASSWORD="${DB_PASSWORD:-postgres}" EUREKA_HOST="${EUREKA_HOST:-localhost}"
JAVA_CMD="java"; [ -x /opt/homebrew/opt/openjdk/bin/java ] && JAVA_CMD=/opt/homebrew/opt/openjdk/bin/java
mkdir -p logs pids
SERVICES="eureka-server api-gateway auth-service election-service voting-service result-service"
port_of() { case "$1" in eureka-server) echo 8761;; api-gateway) echo 8080;; auth-service) echo 8081;;
  election-service) echo 8082;; voting-service) echo 8083;; result-service) echo 8084;; esac; }

case "$1" in
  stop)
    [ -f "pids/$2.pid" ] && kill "$(cat "pids/$2.pid")" 2>/dev/null && rm -f "pids/$2.pid" && echo "Stopped $2" || echo "$2 is not running (no PID file)";;
  start)
    echo " $SERVICES " | grep -q " $2 " || { echo "Unknown service: $2"; exit 1; }
    [ -f "$2/target/$2-1.0.0.jar" ] || { echo "Build first: mvn -B clean package -DskipTests"; exit 1; }
    nohup "$JAVA_CMD" -jar "$2/target/$2-1.0.0.jar" >> "logs/$2.log" 2>&1 &
    echo $! > "pids/$2.pid"
    printf "Starting %s on port %s" "$2" "$(port_of "$2")"
    for _ in $(seq 1 40); do nc -z 127.0.0.1 "$(port_of "$2")" 2>/dev/null && { echo " [ONLINE] — it re-registers with Eureka within ~10s"; exit 0; }; printf "."; sleep 1; done
    echo " [not up after 40s — see logs/$2.log]";;
  status)
    for s in $SERVICES; do nc -z 127.0.0.1 "$(port_of "$s")" 2>/dev/null && echo "  UP    $s :$(port_of "$s")" || echo "  DOWN  $s :$(port_of "$s")"; done;;
  *) echo "usage: $0 stop|start <service> | status"; exit 1;;
esac
