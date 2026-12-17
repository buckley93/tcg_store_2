#!/bin/sh
# Restore a backup into a database. Usage:  ./restore.sh backups/tcgstore-20260101T040000Z.sql.gz
# Uses PGHOST PGPORT PGUSER PGPASSWORD PGDATABASE. The backup was made with --clean, so existing tables are replaced.
# Restore into a fresh/staging database first to check it. Remember: saved addresses are encrypted, and they are
# only readable with the ENCRYPTION_KEY that was in use when they were written.
set -eu
[ $# -eq 1 ] || { echo "usage: $0 <backup.sql.gz>" >&2; exit 2; }
gunzip -c "$1" | psql -v ON_ERROR_STOP=1 --single-transaction
echo "restore finished"
