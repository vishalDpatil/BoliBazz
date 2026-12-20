#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 1 ]; then
  echo "Usage: $0 <path-to-backup.sql.gz>" >&2
  exit 1
fi

BACKUP_FILE="$1"
if [ ! -f "$BACKUP_FILE" ]; then
  echo "Backup file not found: $BACKUP_FILE" >&2
  exit 1
fi

gunzip -c "$BACKUP_FILE" | docker compose exec -T db psql -U "${BOLIBAZZ_DB_USER:-bolibazz}" -d bolibazz -v ON_ERROR_STOP=1
echo "Restored database from $BACKUP_FILE"
