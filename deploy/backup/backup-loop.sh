#!/bin/sh
# Dumps the database every BACKUP_INTERVAL_SECONDS (default 24h) and deletes dumps older than BACKUP_KEEP_DAYS.
# Uses the standard PG* environment variables for the connection. Runs inside the db-backup container.
set -eu

KEEP_DAYS="${BACKUP_KEEP_DAYS:-14}"
INTERVAL="${BACKUP_INTERVAL_SECONDS:-86400}"
DIR=/backups

mkdir -p "$DIR"

while true; do
  STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
  TARGET="$DIR/${PGDATABASE}-${STAMP}.dump"
  if pg_dump --format=custom --no-owner --file="$TARGET.partial"; then
    mv "$TARGET.partial" "$TARGET"
    echo "backup written: $TARGET"
  else
    rm -f "$TARGET.partial"
    echo "backup FAILED at $STAMP" >&2
  fi
  find "$DIR" -name "${PGDATABASE}-*.dump" -mtime "+${KEEP_DAYS}" -delete
  sleep "$INTERVAL"
done
