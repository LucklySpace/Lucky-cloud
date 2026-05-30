#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DEPLOY_DIR="$(dirname "$SCRIPT_DIR")"

SERVICES=(
  im-database
  im-auth
  im-gateway
  im-connect
  im-business
  im-message
  im-oss
  im-ai
  im-analysis
#  im-platform
#  im-meet
)

cd "$DEPLOY_DIR"

for svc in "${SERVICES[@]}"; do
  echo "Building ${svc} ..."
  docker compose -f docker/docker-compose-service.yml build "$svc"
done

echo "All services built."
