#!/usr/bin/env bash
# ==============================================================================
# CivicVote Technologies — Microservices Platform Shutdown Script
# ==============================================================================

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PID_DIR="$PROJECT_DIR/pids"

echo "Stopping all CivicVote microservices..."

# 1. Kill by PID file if exists
if [ -d "$PID_DIR" ]; then
  for pidfile in "$PID_DIR"/*.pid; do
    if [ -f "$pidfile" ]; then
      pid=$(cat "$pidfile")
      service=$(basename "$pidfile" .pid)
      if ps -p "$pid" > /dev/null 2>&1; then
        echo "  - Stopping $service (PID: $pid)..."
        kill "$pid" 2>/dev/null || kill -9 "$pid" 2>/dev/null
      fi
      rm -f "$pidfile"
    fi
  done
  rm -rf "$PID_DIR"
fi

# 2. Kill by port fallback (8080, 8081, 8082, 8083, 8084, 8761)
PORTS=(8080 8081 8082 8083 8084 8761)
for port in "${PORTS[@]}"; do
  pid=$(lsof -ti :$port 2>/dev/null)
  if [ -n "$pid" ]; then
    echo "  - Freeing port $port (PID: $pid)..."
    kill -9 $pid 2>/dev/null || true
  fi
done

echo "All CivicVote services have been stopped."

