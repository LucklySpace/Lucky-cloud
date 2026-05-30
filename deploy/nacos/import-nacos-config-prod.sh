#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

set -a
source "${SCRIPT_DIR}/.env.prod" 2>/dev/null || true
set +a

NACOS_ADDR="${NACOS_SERVER_ADDR:-127.0.0.1:8848}"
GROUP="${NACOS_CONFIG_GROUP:-DEFAULT_GROUP}"
CONFIG_DIR="${SCRIPT_DIR}/prod"

echo "Importing configs to Nacos at ${NACOS_ADDR}, group=${GROUP}, env=prod"

for file in "${CONFIG_DIR}"/*.yml; do
  data_id="$(basename "$file")"
  echo "  -> ${data_id}"
  curl -s -X POST "http://${NACOS_ADDR}/nacos/v1/cs/configs" \
    -d "dataId=${data_id}" \
    -d "group=${GROUP}" \
    -d "tenant=prod" \
    -d "type=yaml" \
    --data-urlencode "content@${file}" > /dev/null
done

echo "Done."
