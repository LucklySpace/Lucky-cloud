#!/usr/bin/env bash
set -euo pipefail

project_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)

service_profiles=(
  "im-gateway/src/main/resources/application-dev.yml"
  "im-gateway/src/main/resources/application-prod.yml"
  "im-business/im-business-service/src/main/resources/application-dev.yml"
  "im-business/im-business-service/src/main/resources/application-prod.yml"
  "im-message/im-message-service/src/main/resources/application-dev.yml"
  "im-message/im-message-service/src/main/resources/application-prod.yml"
  "im-leaf/im-leaf-service/src/main/resources/application-dev.yml"
  "im-leaf/im-leaf-service/src/main/resources/application-prod.yml"
)

nacos_profiles=(
  "deploy/nacos/dev/im-gateway-dev.yml"
  "deploy/nacos/prod/im-gateway-prod.yml"
  "deploy/nacos/dev/im-business-dev.yml"
  "deploy/nacos/prod/im-business-prod.yml"
  "deploy/nacos/dev/im-message-dev.yml"
  "deploy/nacos/prod/im-message-prod.yml"
  "deploy/nacos/dev/im-leaf-dev.yml"
  "deploy/nacos/prod/im-leaf-prod.yml"
)

contains_redis_block() {
  awk '
    /^  data:[[:space:]]*$/ { in_data = 1; next }
    in_data && /^    redis:[[:space:]]*$/ { found = 1 }
    in_data && /^[^[:space:]]/ { in_data = 0 }
    END { exit(found ? 0 : 1) }
  ' "$1"
}

redis_block_has() {
  local key=$1
  local file=$2
  awk -v key="$key" '
    /^    redis:[[:space:]]*$/ { in_redis = 1; next }
    in_redis && $0 ~ "^      " key ":[[:space:]]*" { found = 1 }
    in_redis && /^    [^[:space:]]/ { in_redis = 0 }
    END { exit(found ? 0 : 1) }
  ' "$file"
}

failed=0
for relative_path in "${service_profiles[@]}"; do
  file="$project_root/$relative_path"
  if contains_redis_block "$file"; then
    echo "ERROR: $relative_path 不得覆盖 dev/prod Redis；地址和凭证必须由 Nacos 成对提供。" >&2
    failed=1
  fi
done

for relative_path in "${nacos_profiles[@]}"; do
  file="$project_root/$relative_path"
  for key in host port password; do
    if ! redis_block_has "$key" "$file"; then
      echo "ERROR: $relative_path 缺少 spring.data.redis.$key。" >&2
      failed=1
    fi
  done
done

if ((failed)); then
  exit 1
fi

echo "Redisson 配置契约检查通过：dev/prod Redis 地址与凭证由 Nacos 单一来源管理。"
