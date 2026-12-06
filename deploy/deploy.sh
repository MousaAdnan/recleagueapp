#!/usr/bin/env bash
# Pull the latest main and roll the stack forward. Run on the server from the repo root.
# Flyway applies any new migrations when the backend starts.
set -euo pipefail

cd "$(dirname "$0")/.."
[ -f .env ] || { echo "Missing .env (copy .env.example and fill it in)"; exit 1; }

git fetch --quiet origin
git checkout --quiet main
git pull --ff-only --quiet

COMPOSE="docker compose -f docker-compose.yml -f docker-compose.prod.yml"
$COMPOSE build --pull
$COMPOSE up -d --remove-orphans

echo "Waiting for the backend to report healthy..."
for _ in $(seq 1 40); do
  if [ "$($COMPOSE ps backend --format '{{.Health}}')" = "healthy" ]; then
    echo "Deployed $(git rev-parse --short HEAD)"
    docker image prune -f >/dev/null
    exit 0
  fi
  sleep 3
done
echo "Backend did not become healthy; recent logs:" >&2
$COMPOSE logs --tail 80 backend >&2
exit 1
