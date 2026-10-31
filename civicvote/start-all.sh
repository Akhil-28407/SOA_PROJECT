#!/usr/bin/env bash
# ==============================================================================
# CivicVote Technologies — Microservices Platform Startup Script
# ==============================================================================

set -e

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOG_DIR="$PROJECT_DIR/logs"
PID_DIR="$PROJECT_DIR/pids"

mkdir -p "$LOG_DIR" "$PID_DIR"

export DB_PORT="${DB_PORT:-5433}"
export DB_HOST="${DB_HOST:-localhost}"
export DB_USERNAME="${DB_USERNAME:-postgres}"
export DB_PASSWORD="${DB_PASSWORD:-postgres}"
export EUREKA_HOST="${EUREKA_HOST:-localhost}"

if [ -x "/opt/homebrew/opt/openjdk/bin/java" ]; then
  JAVA_CMD="/opt/homebrew/opt/openjdk/bin/java"
elif command -v java >/dev/null 2>&1; then
  JAVA_CMD="java"
else
  echo "Error: Java runtime not found!"
  exit 1
fi

echo "==================================================================="
echo "  CivicVote Technologies — Starting Microservice Ecosystem"
echo "==================================================================="
echo "  Java Command  : $JAVA_CMD"
echo "  Database Port : $DB_PORT"
echo "  Database User : $DB_USERNAME"
echo "  Logs Dir      : $LOG_DIR"
echo "==================================================================="

# Helper function to wait for a port
wait_for_port() {
  local service_name="$1"
  local port="$2"
  local max_wait=30
  local count=0

  printf "Waiting for %-18s on port %-4s..." "$service_name" "$port"
  while ! nc -z 127.0.0.1 "$port" 2>/dev/null; do
    sleep 1
    count=$((count + 1))
    if [ $count -ge $max_wait ]; then
      echo " [FAILED after ${max_wait}s]"
      echo "Check log file: $LOG_DIR/${service_name}.log"
      exit 1
    fi
  done
  echo " [ONLINE]"
}

# 1. Start Eureka Server
echo ""
echo "[1/6] Launching Eureka Discovery Server (Port 8761)..."
nohup "$JAVA_CMD" -jar "$PROJECT_DIR/eureka-server/target/eureka-server-1.0.0.jar" \
  > "$LOG_DIR/eureka-server.log" 2>&1 &
echo $! > "$PID_DIR/eureka-server.pid"
wait_for_port "eureka-server" 8761

# 2. Start Auth Service
echo ""
echo "[2/6] Launching Auth Service (Port 8081)..."
nohup "$JAVA_CMD" -jar "$PROJECT_DIR/auth-service/target/auth-service-1.0.0.jar" \
  > "$LOG_DIR/auth-service.log" 2>&1 &
echo $! > "$PID_DIR/auth-service.pid"
wait_for_port "auth-service" 8081

# 3. Start Election Service
echo ""
echo "[3/6] Launching Election Service (Port 8082)..."
nohup "$JAVA_CMD" -jar "$PROJECT_DIR/election-service/target/election-service-1.0.0.jar" \
  > "$LOG_DIR/election-service.log" 2>&1 &
echo $! > "$PID_DIR/election-service.pid"
wait_for_port "election-service" 8082

# 4. Start Voting Service
echo ""
echo "[4/6] Launching Voting Service (Port 8083)..."
nohup "$JAVA_CMD" -jar "$PROJECT_DIR/voting-service/target/voting-service-1.0.0.jar" \
  > "$LOG_DIR/voting-service.log" 2>&1 &
echo $! > "$PID_DIR/voting-service.pid"
wait_for_port "voting-service" 8083

# 5. Start Result Service
echo ""
echo "[5/6] Launching Result Service (Port 8084)..."
nohup "$JAVA_CMD" -jar "$PROJECT_DIR/result-service/target/result-service-1.0.0.jar" \
  > "$LOG_DIR/result-service.log" 2>&1 &
echo $! > "$PID_DIR/result-service.pid"
wait_for_port "result-service" 8084

# 6. Start API Gateway
echo ""
echo "[6/6] Launching Spring Cloud API Gateway (Port 8080)..."
nohup "$JAVA_CMD" -jar "$PROJECT_DIR/api-gateway/target/api-gateway-1.0.0.jar" \
  > "$LOG_DIR/api-gateway.log" 2>&1 &
echo $! > "$PID_DIR/api-gateway.pid"
wait_for_port "api-gateway" 8080

echo ""
echo "==================================================================="
echo "  All 6 CivicVote Microservices are ONLINE and OPERATIONAL!"
echo "==================================================================="
echo "  API Gateway Dashboard : http://localhost:8080"
echo "  Eureka Registry       : http://localhost:8761"
echo "  Auth Service          : http://localhost:8081"
echo "  Election Service      : http://localhost:8082"
echo "  Voting Service        : http://localhost:8083"
echo "  Result Service        : http://localhost:8084"
echo "==================================================================="
echo "  To run live demonstration: ./demo.sh"
echo "  To stop all services     : ./stop-all.sh"
echo "==================================================================="
