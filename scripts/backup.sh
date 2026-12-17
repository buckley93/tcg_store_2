#!/bin/sh
# Daily PostgreSQL backup: pg_dump -> gzip, prune old files.
# Uses the standard libpq env vars: PGHOST PGPORT PGUSER PGPASSWORD PGDATABASE.
# Optional: BACKUP_DIR (default /backups), KEEP_DAYS (default 14).
set -eu
BACKUP_DIR="${BACKUP_DIR:-/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
mkdir -p "$BACKUP_DIR"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
SQL="$BACKUP_DIR/tcgstore-$STAMP.sql"

pg_dump --no-owner --clean --if-exists -f "$SQL"        # fails loudly (set -e) if the dump fails
gzip -f "$SQL"
gzip -t "$SQL.gz"                                        # make sure the archive is readable
if [ "$(wc -c < "$SQL.gz")" -lt 200 ]; then echo "backup suspiciously small, removing" >&2; rm -f "$SQL.gz"; exit 1; fi

find "$BACKUP_DIR" -name 'tcgstore-*.sql.gz' -mtime +"$KEEP_DAYS" -delete
echo "backup ok: $SQL.gz"
