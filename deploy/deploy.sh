#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_NAME="local"
ACTION="up"
WITH_CONFIG=false

usage() {
  cat <<'EOF'
Usage:
  deploy/deploy.sh [action] [options]

Actions:
  up              Start Docker infrastructure and initialize PostgreSQL data volume (default)
  infra           Start infrastructure only
  kafka           Start Kafka only and initialize IM topics
  sentinel        Start Sentinel Dashboard only
  config          Publish Nacos config only
  status          Show compose service status
  logs            Follow compose logs
  down            Stop and remove containers

Options:
  -e, --env <local|dev|prod>  Nacos config environment. Default: local
      --with-config           Also publish Nacos config after infrastructure is ready
  -h, --help                  Show this help

Examples:
  deploy/deploy.sh
  deploy/deploy.sh up --with-config
  deploy/deploy.sh down
EOF
}

if [[ $# -gt 0 && "$1" != -* ]]; then
  ACTION="$1"
  shift
fi

while [[ $# -gt 0 ]]; do
  case "$1" in
    -e|--env)
      ENV_NAME="${2:-}"
      shift 2
      ;;
    --with-config)
      WITH_CONFIG=true
      shift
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

case "${ACTION}" in
  up|infra|kafka|sentinel|config|status|logs|down) ;;
  *)
    echo "Unsupported action: ${ACTION}" >&2
    usage >&2
    exit 2
    ;;
esac

case "${ENV_NAME}" in
  local|dev|prod) ;;
  *)
    echo "Unsupported env: ${ENV_NAME}. Expected local, dev, or prod." >&2
    exit 2
    ;;
esac

if [[ "${ENV_NAME}" != "local" && "${ACTION}" =~ ^(up|infra)$ ]]; then
  echo "Docker infrastructure initialization uses local compose files. Use --env local for up/infra." >&2
  echo "For ${ENV_NAME}, run config publishing explicitly: deploy/deploy.sh config --env ${ENV_NAME}" >&2
  exit 2
fi

require_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Required command not found: $1" >&2
    exit 1
  fi
}

require_command docker
require_command curl

cd "${SCRIPT_DIR}"

COMPOSE_FILES=(-f docker/docker-compose.yml)
COMPOSE_ENV=(--env-file docker/.env)
COMPOSE_PROJECT=(-p lucky-cloud)

compose() {
  docker compose "${COMPOSE_PROJECT[@]}" "${COMPOSE_ENV[@]}" "${COMPOSE_FILES[@]}" "$@"
}

wait_http() {
  local name="$1"
  local url="$2"
  local attempts="${3:-60}"
  local i
  for ((i = 1; i <= attempts; i++)); do
    if curl -fsS --connect-timeout 2 --max-time 5 "${url}" >/dev/null; then
      echo "${name} is ready."
      return 0
    fi
    sleep 2
  done
  echo "Timed out waiting for ${name}: ${url}" >&2
  return 1
}

wait_kafka() {
  local attempts="${1:-60}"
  local i
  for ((i = 1; i <= attempts; i++)); do
    if compose exec -T kafka /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:29092 >/dev/null 2>&1; then
      echo "Kafka is ready."
      return 0
    fi
    sleep 2
  done
  echo "Timed out waiting for Kafka." >&2
  return 1
}

prepare_sentinel_dashboard() {
  local version="${SENTINEL_DASHBOARD_VERSION:-1.8.8}"
  local jar_path="${SCRIPT_DIR}/sentinel/sentinel-dashboard-${version}.jar"
  local url="https://github.com/alibaba/Sentinel/releases/download/${version}/sentinel-dashboard-${version}.jar"

  if [[ -f "${jar_path}" ]]; then
    return 0
  fi

  mkdir -p "${SCRIPT_DIR}/sentinel"
  echo "Downloading Sentinel Dashboard ${version}..."
  curl -fL --retry 3 --retry-delay 2 -o "${jar_path}" "${url}"
}

start_infra() {
  echo "Starting infrastructure..."
  prepare_sentinel_dashboard
  compose up -d redis postgres minio nsfw nacos sentinel-dashboard rabbitmq kafka livekit
  wait_http "Nacos" "http://127.0.0.1:8080/v3/console/health/readiness" 90
  wait_kafka 90
  compose up kafka-init
}

start_kafka() {
  echo "Starting Kafka..."
  compose up -d kafka
  wait_kafka 90
  compose up kafka-init
}

start_sentinel() {
  echo "Starting Sentinel Dashboard..."
  prepare_sentinel_dashboard
  compose up -d sentinel-dashboard
}

publish_config() {
  echo "Publishing Nacos configs for ${ENV_NAME}..."
  "${SCRIPT_DIR}/nacos/deploy-nacos-config.sh" --env "${ENV_NAME}"
}

case "${ACTION}" in
  up)
    start_infra
    if [[ "${WITH_CONFIG}" == "true" ]]; then
      publish_config
    fi
    compose ps
    ;;
  infra)
    start_infra
    compose ps
    ;;
  kafka)
    start_kafka
    compose ps kafka kafka-init
    ;;
  sentinel)
    start_sentinel
    compose ps sentinel-dashboard
    ;;
  config)
    publish_config
    ;;
  status)
    compose ps
    ;;
  logs)
    compose logs -f --tail=200
    ;;
  down)
    compose down
    ;;
esac
