#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

ENV_NAME="dev"
DRY_RUN=false
RENDER_PLACEHOLDERS=true
SKIP_HEALTH=false
TARGET_DATA_ID=""

usage() {
  cat <<'EOF'
Usage:
  deploy/nacos/deploy-nacos-config.sh [options]

Options:
  -e, --env <dev|local|prod>   Target config directory and env file. Default: dev
      --dry-run                Validate and print planned uploads without publishing
      --no-render              Publish raw YAML without replacing ${VAR} placeholders
      --skip-health            Skip Nacos readiness check
      --data-id <file.yml>     Publish one YAML dataId only
  -h, --help                   Show this help

Environment:
  The script loads deploy/nacos/.env.<env> first, then keeps existing shell env overrides.
  Common variables:
    NACOS_SERVER_ADDR          API host:port, default 127.0.0.1:8848
    NACOS_CONSOLE_ADDR         Console host:port, default 127.0.0.1:8080
    NACOS_CONFIG_GROUP         Nacos group, default DEFAULT_GROUP
    NACOS_NAMESPACE            Nacos namespace/tenant. Default: dev/prod for dev/prod, empty for local
    NACOS_USERNAME/PASSWORD    Optional Nacos login credentials

Examples:
  deploy/nacos/deploy-nacos-config.sh --env dev --dry-run
  IM_REDIS_PASSWORD=xxx deploy/nacos/deploy-nacos-config.sh --env dev
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -e|--env)
      ENV_NAME="${2:-}"
      shift 2
      ;;
    --dry-run)
      DRY_RUN=true
      shift
      ;;
    --no-render)
      RENDER_PLACEHOLDERS=false
      shift
      ;;
    --skip-health)
      SKIP_HEALTH=true
      shift
      ;;
    --data-id)
      TARGET_DATA_ID="${2:-}"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

case "${ENV_NAME}" in
  dev|local|prod) ;;
  *)
    echo "Unsupported env: ${ENV_NAME}. Expected dev, local, or prod." >&2
    exit 2
    ;;
esac

ENV_FILE="${SCRIPT_DIR}/.env.${ENV_NAME}"
CONFIG_DIR="${SCRIPT_DIR}/${ENV_NAME}"

if [[ ! -d "${CONFIG_DIR}" ]]; then
  echo "Config directory not found: ${CONFIG_DIR}" >&2
  exit 1
fi

if [[ -f "${ENV_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a
else
  echo "Env file not found: ${ENV_FILE}" >&2
  exit 1
fi

# Backward-compatible aliases. Existing env vars still win over .env defaults.
export IM_REDIS_PASSWORD="${IM_REDIS_PASSWORD:-${REDIS_PASSWORD:-}}"
export IM_MESSAGE_RABBITMQ_PASSWORD="${IM_MESSAGE_RABBITMQ_PASSWORD:-${RABBITMQ_DEFAULT_PASS:-${RABBITMQ_PASS:-}}}"
export IM_CONNECT_RABBITMQ_PASSWORD="${IM_CONNECT_RABBITMQ_PASSWORD:-${RABBITMQ_DEFAULT_PASS:-${RABBITMQ_PASS:-}}}"
export IM_BUSINESS_RABBITMQ_PASSWORD="${IM_BUSINESS_RABBITMQ_PASSWORD:-${RABBITMQ_DEFAULT_PASS:-${RABBITMQ_PASS:-}}}"
export IM_OSS_DB_PASSWORD="${IM_OSS_DB_PASSWORD:-${POSTGRES_PASSWORD:-${DB_PASS:-}}}"
export IM_LEAF_DB_PASSWORD="${IM_LEAF_DB_PASSWORD:-${POSTGRES_PASSWORD:-${DB_PASS:-}}}"
export IM_OSS_ACCESS_KEY="${IM_OSS_ACCESS_KEY:-${MINIO_ROOT_USER:-${MINIO_ACCESS_KEY:-}}}"
export IM_OSS_SECRET_KEY="${IM_OSS_SECRET_KEY:-${MINIO_ROOT_PASSWORD:-${MINIO_SECRET_KEY:-}}}"
export IM_TRANSLATION_CUSTOM_HTTP_API_KEY="${IM_TRANSLATION_CUSTOM_HTTP_API_KEY:-${TRANSLATION_ADAPTER_API_KEY:-}}"

NACOS_ADDR="${NACOS_SERVER_ADDR:-127.0.0.1:8848}"
NACOS_CONSOLE_ADDR="${NACOS_CONSOLE_ADDR:-127.0.0.1:8080}"
GROUP="${NACOS_CONFIG_GROUP:-DEFAULT_GROUP}"
case "${ENV_NAME}" in
  local) DEFAULT_NAMESPACE="" ;;
  *) DEFAULT_NAMESPACE="${ENV_NAME}" ;;
esac
NAMESPACE="${NACOS_NAMESPACE:-${DEFAULT_NAMESPACE}}"

require_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Required command not found: $1" >&2
    exit 1
  fi
}

require_command curl
require_command perl

if [[ "${ENV_NAME}" == "prod" ]]; then
  if env | grep -E '=(CHANGE_ME|change_me)$' >/dev/null; then
    echo "Production env still contains CHANGE_ME values. Refusing to publish." >&2
    exit 1
  fi
fi

TMP_DIR="$(mktemp -d)"
cleanup() {
  rm -rf "${TMP_DIR}"
}
trap cleanup EXIT

render_file() {
  local src="$1"
  local dst="$2"
  if [[ "${RENDER_PLACEHOLDERS}" == "false" ]]; then
    cp "${src}" "${dst}"
    return
  fi
  perl -Mstrict -Mwarnings -pe '
    my $round = 0;
    while (s/\$\{([A-Za-z_][A-Za-z0-9_]*)(?::([^{}]*))?\}/
      exists $ENV{$1} && $ENV{$1} ne "" ? $ENV{$1} :
      defined $2 ? $2 :
      die "Missing required env var: $1\n"
    /gex) {
      die "Too many placeholder render rounds\n" if ++$round > 20;
    }
  ' "${src}" > "${dst}"
}

redacted_preview() {
  local file="$1"
  perl -pe 's/(password|secret|secretkey|accesskey|token|privateKey|private-key)(\s*:\s*).+/$1$2*******/i' "${file}" | sed -n '1,12p'
}

nacos_url() {
  printf 'http://%s/nacos/v1/%s' "${NACOS_ADDR}" "$1"
}

nacos_console_url() {
  printf 'http://%s/v3/console/%s' "${NACOS_CONSOLE_ADDR}" "$1"
}

check_health() {
  if [[ "${SKIP_HEALTH}" == "true" || "${DRY_RUN}" == "true" ]]; then
    return
  fi
  local url
  url="$(nacos_console_url 'health/readiness')"
  local i
  for ((i = 1; i <= 30; i++)); do
    if curl -fsS --connect-timeout 3 --max-time 10 "${url}" >/dev/null; then
      return
    fi
    sleep 2
  done
  echo "Nacos readiness check failed: ${url}" >&2
  exit 1
}

login_token() {
  if [[ -z "${NACOS_USERNAME:-}" || -z "${NACOS_PASSWORD:-}" ]]; then
    return
  fi
  local body token
  body="$(curl -fsS -X POST "$(nacos_url 'auth/login')" \
    -d "username=${NACOS_USERNAME}" \
    -d "password=${NACOS_PASSWORD}")"
  token="$(printf '%s' "${body}" | sed -n 's/.*"accessToken"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')"
  if [[ -z "${token}" ]]; then
    echo "Nacos login did not return accessToken." >&2
    exit 1
  fi
  printf '%s' "${token}"
}

publish_config() {
  local file="$1"
  local data_id="$2"
  local token="$3"
  local type="${4:-yaml}"
  local response http_code response_file
  response_file="${TMP_DIR}/response-${data_id}.txt"

  local args=(
    -sS
    -o "${response_file}"
    -w "%{http_code}"
    -X POST "$(nacos_url 'cs/configs')"
    -d "dataId=${data_id}"
    -d "group=${GROUP}"
    -d "type=${type}"
    --data-urlencode "content@${file}"
  )
  if [[ -n "${NAMESPACE}" ]]; then
    args+=( -d "tenant=${NAMESPACE}" )
  fi
  if [[ -n "${token}" ]]; then
    args+=( -d "accessToken=${token}" )
  fi

  http_code="$(curl "${args[@]}")"
  response="$(cat "${response_file}")"
  if [[ "${http_code}" != "200" || "${response}" != "true" ]]; then
    echo "Publish failed: dataId=${data_id}, http=${http_code}, response=${response}" >&2
    exit 1
  fi
}

CONFIG_FILES=()
while IFS= read -r config_file; do
  if [[ -z "${TARGET_DATA_ID}" || "$(basename "${config_file}")" == "${TARGET_DATA_ID}" ]]; then
    CONFIG_FILES+=("${config_file}")
  fi
done < <(find "${CONFIG_DIR}" -maxdepth 1 -type f -name '*.yml' | sort)
if [[ "${#CONFIG_FILES[@]}" -eq 0 ]]; then
  echo "No matching YAML config found in ${CONFIG_DIR}: ${TARGET_DATA_ID:-*.yml}" >&2
  exit 1
fi

echo "Nacos config deploy"
echo "  env       : ${ENV_NAME}"
echo "  server    : ${NACOS_ADDR}"
echo "  namespace : ${NAMESPACE:-<public>}"
echo "  group     : ${GROUP}"
echo "  render    : ${RENDER_PLACEHOLDERS}"
echo "  dry-run   : ${DRY_RUN}"
echo "  dataId    : ${TARGET_DATA_ID:-<all>}"

check_health
TOKEN=""
if [[ "${DRY_RUN}" == "false" ]]; then
  TOKEN="$(login_token)"
fi

for src in "${CONFIG_FILES[@]}"; do
  data_id="$(basename "${src}")"
  rendered="${TMP_DIR}/${data_id}"
  render_file "${src}" "${rendered}"

  if grep -nE '\$\{[A-Za-z_][A-Za-z0-9_]*(:[^}]*)?\}' "${rendered}" >/dev/null; then
    echo "Unresolved placeholders remain in ${data_id}:" >&2
    grep -nE '\$\{[A-Za-z_][A-Za-z0-9_]*(:[^}]*)?\}' "${rendered}" >&2
    exit 1
  fi

  checksum="$(shasum -a 256 "${rendered}" | awk '{print $1}')"
  echo "  -> ${data_id} sha256=${checksum:0:12}"
  if [[ "${DRY_RUN}" == "true" ]]; then
    redacted_preview "${rendered}" | sed 's/^/     /'
    continue
  fi
  publish_config "${rendered}" "${data_id}" "${TOKEN}"
done

# JSON 配置（如 Sentinel 网关流控/熔断规则）：dataId = 文件名去掉 .json、type=json，
# 与 Sentinel 数据源约定一致（im-gateway-gw-flow-rules.json -> dataId im-gateway-gw-flow-rules）。
if [[ -z "${TARGET_DATA_ID}" ]]; then
while IFS= read -r src; do
  data_id="$(basename "${src}" .json)"
  rendered="${TMP_DIR}/${data_id}.json"
  render_file "${src}" "${rendered}"

  if grep -nE '\$\{[A-Za-z_][A-Za-z0-9_]*(:[^}]*)?\}' "${rendered}" >/dev/null; then
    echo "Unresolved placeholders remain in ${data_id}:" >&2
    grep -nE '\$\{[A-Za-z_][A-Za-z0-9_]*(:[^}]*)?\}' "${rendered}" >&2
    exit 1
  fi

  checksum="$(shasum -a 256 "${rendered}" | awk '{print $1}')"
  echo "  -> ${data_id} (json) sha256=${checksum:0:12}"
  if [[ "${DRY_RUN}" == "true" ]]; then
    sed 's/^/     /' "${rendered}"
    continue
  fi
  publish_config "${rendered}" "${data_id}" "${TOKEN}" "json"
done < <(find "${CONFIG_DIR}" -maxdepth 1 -type f -name '*.json' | sort)
fi

echo "Nacos config deploy finished."
