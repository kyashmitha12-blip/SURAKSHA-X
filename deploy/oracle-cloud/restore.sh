#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

BACKUP="${1:-}"
if [[ -z "$BACKUP" || ! -f "$BACKUP" ]]; then
  echo "Usage: ./restore.sh backups/suraksha-YYYYMMDDTHHMMSSZ.sql.gz" >&2
  exit 1
fi

echo "Stopping web-facing services before restore..."
docker compose --env-file .env -f docker-compose.prod.yml stop caddy web backend

gunzip -c "$BACKUP" | docker compose --env-file .env -f docker-compose.prod.yml exec -T mysql \
  sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"'

echo "Restore complete. Starting services..."
docker compose --env-file .env -f docker-compose.prod.yml up -d
