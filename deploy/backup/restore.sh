#!/bin/sh
# Restores a dump made by the db-backup service into the running postgres container.
#   deploy/backup/restore.sh <project> <path-to-dump>
# Example: deploy/backup/restore.sh mori-prod backups/mori-20261012T020000Z.dump
# This REPLACES the contents of the database. Stop the backend first: docker compose -p <project> stop backend admin edge
set -eu

if [ "$#" -ne 2 ]; then
  echo "usage: $0 <compose-project> <dump-file>" >&2
  exit 2
fi
PROJECT="$1"
DUMP="$2"
[ -f "$DUMP" ] || { echo "dump file not found: $DUMP" >&2; exit 1; }

CONTAINER="$(docker ps --filter "label=com.docker.compose.project=$PROJECT" --filter "label=com.docker.compose.service=postgres" --format '{{.Names}}' | head -n 1)"
[ -n "$CONTAINER" ] || { echo "postgres container for project $PROJECT is not running" >&2; exit 1; }

printf 'This replaces the database in %s with %s. Type YES to continue: ' "$CONTAINER" "$DUMP"
read -r answer
[ "$answer" = "YES" ] || { echo "cancelled"; exit 1; }

docker exec -i "$CONTAINER" sh -c 'pg_restore --clean --if-exists --no-owner -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < "$DUMP"
echo "restore finished"
