#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
umask 077

mkdir -p backups
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"

docker compose --env-file .env -f docker-compose.prod.yml exec -T mysql \
  sh -c 'exec mysqldump --single-transaction --quick --routines --triggers -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' \
  | gzip > "backups/suraksha-${STAMP}.sql.gz"

find backups -type f -name 'suraksha-*.sql.gz' -mtime +14 -delete
echo "Backup written: $(pwd)/backups/suraksha-${STAMP}.sql.gz"
echo "Copy backups off the instance regularly; they are not a substitute for a separate block volume."
