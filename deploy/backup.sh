#!/usr/bin/env bash
# Nightly Postgres dump, kept for 14 days. Optionally copies each dump to S3 when
# BACKUP_S3_URI is set (e.g. s3://my-bucket/recleagueapp) and the AWS CLI can reach it
# (the instance role in cloudformation.yml can be given access).
#
# Cron example (as the deploy user):
#   15 3 * * * /opt/recleagueapp/deploy/backup.sh >> /var/log/recleagueapp-backup.log 2>&1
set -euo pipefail

cd "$(dirname "$0")/.."
ENV_FILE="${ENV_FILE:-.env}"
set -a; . "$ENV_FILE"; set +a

BACKUP_DIR="${BACKUP_DIR:-/var/backups/recleagueapp}"
mkdir -p "$BACKUP_DIR"
FILE="$BACKUP_DIR/cricket_app-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"

docker compose --env-file "$ENV_FILE" exec -T db pg_dump -U "${POSTGRES_USER:-cricket}" -d "${POSTGRES_DB:-cricket_app}" --no-owner \
  | gzip > "$FILE"
echo "Wrote $FILE ($(du -h "$FILE" | cut -f1))"

if [ -n "${BACKUP_S3_URI:-}" ]; then
  aws s3 cp --only-show-errors "$FILE" "$BACKUP_S3_URI/"
  echo "Copied to $BACKUP_S3_URI"
fi

find "$BACKUP_DIR" -name 'cricket_app-*.sql.gz' -mtime +14 -delete
