#!/usr/bin/env bash
# ==============================================================================
# CivicVote — private PostgreSQL for local demos
#   ./dev-db.sh start   create (first time) + start a cluster on port 5433 and the 4 databases
#   ./dev-db.sh stop    stop it
#   ./dev-db.sh reset   delete all data and start fresh
#   ./dev-db.sh status
# Data lives in civicvote/.pgdata (git-ignored). User/password: postgres/postgres,
# which matches the defaults in every service's application.yml. It does not touch
# any other PostgreSQL installation on this machine.
# ==============================================================================
set -e
cd "$(dirname "$0")"
PORT="${DB_PORT:-5433}"
DATA="$PWD/.pgdata"
DATABASES=(civicvote_auth civicvote_election civicvote_voting civicvote_result)

find_bin() {
  for d in /opt/homebrew/opt/postgresql@17/bin /opt/homebrew/opt/postgresql@16/bin /opt/homebrew/opt/postgresql@15/bin \
           /opt/homebrew/opt/postgresql@14/bin /usr/local/opt/postgresql@14/bin /Library/PostgreSQL/17/bin /usr/lib/postgresql/*/bin; do
    [ -x "$d/pg_ctl" ] && { echo "$d"; return; }
  done
  command -v pg_ctl >/dev/null && dirname "$(command -v pg_ctl)" && return
  echo "PostgreSQL binaries (pg_ctl/initdb) not found. Install with: brew install postgresql@14" >&2; exit 1
}
BIN="$(find_bin)"
PSQL() { PGPASSWORD=postgres "$BIN/psql" -h localhost -p "$PORT" -U postgres "$@"; }

start() {
  if [ ! -f "$DATA/PG_VERSION" ]; then
    echo "Initialising new cluster in $DATA ..."
    PWFILE="$(mktemp)"; echo postgres > "$PWFILE"
    "$BIN/initdb" -D "$DATA" -U postgres --pwfile="$PWFILE" -A scram-sha-256 >/dev/null
    rm -f "$PWFILE"
  fi
  if "$BIN/pg_ctl" -D "$DATA" status >/dev/null 2>&1; then
    echo "PostgreSQL already running on port $PORT"
  else
    if nc -z 127.0.0.1 "$PORT" 2>/dev/null; then echo "Port $PORT is already used by another program." >&2; exit 1; fi
    "$BIN/pg_ctl" -D "$DATA" -o "-p $PORT -c unix_socket_directories=''" -l "$DATA/server.log" -w start >/dev/null
    echo "PostgreSQL started on port $PORT"
  fi
  for db in "${DATABASES[@]}"; do
    PSQL -tAc "SELECT 1 FROM pg_database WHERE datname='$db'" | grep -q 1 || { PSQL -qc "CREATE DATABASE $db"; echo "  created $db"; }
  done
  echo "Databases ready: ${DATABASES[*]}"
}
stop() { "$BIN/pg_ctl" -D "$DATA" status >/dev/null 2>&1 && "$BIN/pg_ctl" -D "$DATA" stop -m fast >/dev/null && echo "PostgreSQL stopped" || echo "PostgreSQL not running"; }

case "${1:-start}" in
  start) start ;;
  stop) stop ;;
  reset) stop; rm -rf "$DATA"; start ;;
  status) "$BIN/pg_ctl" -D "$DATA" status || true ;;
  *) echo "usage: $0 start|stop|reset|status"; exit 1 ;;
esac
