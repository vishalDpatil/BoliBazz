#!/usr/bin/env bash
set -euo pipefail

BACKUP_DIR="${1:-./backups}"
mkdir -p "$BACKUP_DIR"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="$BACKUP_DIR/bolibazz-$STAMP.sql.gz"

docker compose exec -T db pg_dump -U "${BOLIBAZZ_DB_USER:-bolibazz}" -d bolibazz --clean --if-exists | gzip > "$OUT_FILE"
echo "Backup written to $OUT_FILE"
