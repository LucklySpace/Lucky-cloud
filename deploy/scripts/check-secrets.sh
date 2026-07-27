#!/usr/bin/env bash
# ============================================================
# 上线前生产密钥校验：确保必需密钥已注入、且未沿用弱默认值。
#   用法： deploy/scripts/check-secrets.sh [env文件]
#     不传参 → 校验当前进程环境变量；传参 → 先 source 该 env 文件再校验。
#   退出码： 0=全部通过；1=有缺失/弱值（CI 与部署脚本应据此中止）。
# 兼容 bash 3.2（macOS 自带）——不用关联数组。
# ============================================================
set -u

ENV_FILE="${1:-}"
if [ -n "$ENV_FILE" ]; then
  [ -f "$ENV_FILE" ] || { echo "✗ env 文件不存在: $ENV_FILE"; exit 1; }
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

# Compose 与应用配置里有少量历史别名，这里统一归一，避免同一密码字段重复维护。
DB_PASSWORD="${DB_PASSWORD:-${POSTGRES_PASSWORD:-}}"
IM_DATABASE_DB_PASSWORD="${IM_DATABASE_DB_PASSWORD:-${DB_PASSWORD:-}}"
IM_LEAF_DB_PASSWORD="${IM_LEAF_DB_PASSWORD:-${DB_PASSWORD:-}}"
IM_OSS_DB_PASSWORD="${IM_OSS_DB_PASSWORD:-${DB_PASSWORD:-}}"
RABBITMQ_PASSWORD="${RABBITMQ_PASSWORD:-${RABBITMQ_DEFAULT_PASS:-}}"
MINIO_ACCESS_KEY="${MINIO_ACCESS_KEY:-${MINIO_ROOT_USER:-}}"
MINIO_SECRET_KEY="${MINIO_SECRET_KEY:-${MINIO_ROOT_PASSWORD:-}}"
IM_OSS_ACCESS_KEY="${IM_OSS_ACCESS_KEY:-${MINIO_ACCESS_KEY:-}}"
IM_OSS_SECRET_KEY="${IM_OSS_SECRET_KEY:-${MINIO_SECRET_KEY:-}}"

# 必须非空的密钥（未注入即不合规）。本脚本按生产发布口径检查，本地开发弱值会被拦截。
REQUIRED="
  IM_AUTH_AES_KEY IM_AUTH_SIGN_SECRET IM_AUTH_RSA_SECRET IM_AUTH_JWT_SECRET JWT_SECRET
  IM_RSA_CURRENT_PUBLIC_KEY IM_RSA_CURRENT_PRIVATE_KEY
  DB_PASSWORD IM_DATABASE_DB_PASSWORD IM_LEAF_DB_PASSWORD IM_OSS_DB_PASSWORD AI_DB_PASSWORD
  REDIS_PASSWORD RABBITMQ_PASSWORD
  MINIO_ACCESS_KEY MINIO_SECRET_KEY IM_OSS_ACCESS_KEY IM_OSS_SECRET_KEY
  NACOS_AUTH_TOKEN NACOS_AUTH_IDENTITY_KEY NACOS_AUTH_IDENTITY_VALUE
  SENTINEL_DASHBOARD_PASSWORD
"

# 已知弱默认值（沿用即等于裸奔）
weak_value_of() {
  case "$1" in
    DB_PASSWORD) echo "123456" ;;
    IM_DATABASE_DB_PASSWORD) echo "lucky" ;;
    IM_LEAF_DB_PASSWORD|IM_OSS_DB_PASSWORD) echo "lucky" ;;
    AI_DB_PASSWORD) echo "postgres" ;;
    RABBITMQ_PASSWORD) echo "guest" ;;
    MINIO_ACCESS_KEY|REDIS_PASSWORD) echo "lucky" ;;
    MINIO_SECRET_KEY) echo "lucky_admin" ;;
    NACOS_AUTH_TOKEN) echo "SecretKey012345678901234567890123456789012345678901234567890123456789" ;;
    NACOS_AUTH_IDENTITY_KEY) echo "lucky-nacos" ;;
    NACOS_AUTH_IDENTITY_VALUE) echo "lucky-cloud" ;;
    SENTINEL_DASHBOARD_PASSWORD) echo "lucky_sentinel" ;;
    *) echo "" ;;
  esac
}

is_weak_value() {
  name="$1"
  val="$2"
  weak="$(weak_value_of "$name")"
  if [ -n "$weak" ] && [ "$val" = "$weak" ]; then
    return 0
  fi
  case "$val" in
    123456|admin|password|guest|nacos|postgres|lucky|lucky_admin|lucky_sentinel|change_me|CHANGE_ME|changeme)
      return 0
      ;;
    *)
      return 1
      ;;
  esac
}

fail=0

for name in $REQUIRED; do
  eval "val=\${$name:-}"
  if [ -z "$val" ]; then
    echo "✗ 缺失: $name"
    fail=1
    continue
  fi
  if is_weak_value "$name" "$val"; then
    echo "✗ 弱默认值(必须覆盖): $name=$val"
    fail=1
  fi
done

# AES 密钥长度必须 16/24/32（否则 im-auth 启动即崩）
aes="${IM_AUTH_AES_KEY:-}"
if [ -n "$aes" ]; then
  len=${#aes}
  if [ "$len" != 16 ] && [ "$len" != 24 ] && [ "$len" != 32 ]; then
    echo "✗ IM_AUTH_AES_KEY 长度=$len，必须为 16/24/32"
    fail=1
  fi
fi

if [ "$fail" = 0 ]; then
  echo "✓ 生产密钥校验通过：必需项齐全、无弱默认值。"
else
  echo "—— 校验未通过：请对照 deploy/docker/.env、deploy/nacos/.env.prod 或运维密钥文件补齐后重试 ——"
fi
exit "$fail"
