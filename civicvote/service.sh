#!/usr/bin/env bash
# ==============================================================================
# Stop / start ONE microservice instance — for the live fault-tolerance and
# load-balancing demos.
#   ./service.sh stop  result-service            stop the default instance
#   ./service.sh start result-service            start the default instance
#   ./service.sh start voting-service 8093       start an EXTRA instance on port 8093
#   ./service.sh stop  voting-service 8093       stop that extra instance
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

SVC="$2"; PORT="${3:-$(port_of "$2")}"
NAME="$SVC"; [ -n "$3" ] && NAME="$SVC-$3"          # extra instances get their own pid/log file

case "$1" in
  stop)
    PID=$(cat "pids/$NAME.pid" 2>/dev/null)
    if [ -n "$PID" ] && ps -p "$PID" -o command= 2>/dev/null | grep -q "$SVC-1.0.0.jar"; then
      kill "$PID" && echo "Stopped $NAME"
    else
      echo "$NAME is not running"
    fi
    rm -f "pids/$NAME.pid";;
  start)
    echo " $SERVICES " | grep -q " $SVC " || { echo "Unknown service: $SVC"; exit 1; }
    [ -f "$SVC/target/$SVC-1.0.0.jar" ] || { echo "Build first: mvn -B clean package -DskipTests"; exit 1; }
    nc -z 127.0.0.1 "$PORT" 2>/dev/null && { echo "Port $PORT already in use"; exit 1; }
    SERVER_PORT="$PORT" nohup "$JAVA_CMD" -jar "$SVC/target/$SVC-1.0.0.jar" --server.port="$PORT" >> "logs/$NAME.log" 2>&1 &
    echo $! > "pids/$NAME.pid"
    printf "Starting %s on port %s" "$NAME" "$PORT"
    for _ in $(seq 1 40); do nc -z 127.0.0.1 "$PORT" 2>/dev/null && { echo " [ONLINE] — registers with Eureka as $(echo "$SVC" | tr a-z A-Z):$PORT within ~10s"; exit 0; }; printf "."; sleep 1; done
    echo " [not up after 40s — see logs/$NAME.log]";;
  status)
    for s in $SERVICES; do nc -z 127.0.0.1 "$(port_of "$s")" 2>/dev/null && echo "  UP    $s :$(port_of "$s")" || echo "  DOWN  $s :$(port_of "$s")"; done
    for f in pids/*-[0-9]*.pid; do [ -f "$f" ] || continue; n=$(basename "$f" .pid); p=${n##*-}
      nc -z 127.0.0.1 "$p" 2>/dev/null && echo "  UP    $n :$p (extra instance)" || echo "  DOWN  $n :$p (extra instance)"; done;;
  *) echo "usage: $0 stop|start <service> [port] | status"; exit 1;;
esac
