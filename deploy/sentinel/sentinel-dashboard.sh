#!/usr/bin/env bash
set -euo pipefail

VERSION="${SENTINEL_DASHBOARD_VERSION:-1.8.8}"
BASE_DIR="${SENTINEL_BASE_DIR:-/opt/lucky-cloud/sentinel}"
PORT="${SENTINEL_DASHBOARD_PORT:-8858}"
NAME="${SENTINEL_CONTAINER_NAME:-lucky-cloud-sentinel}"
JAR="${BASE_DIR}/sentinel-dashboard-${VERSION}.jar"
IMAGE="${SENTINEL_JAVA_IMAGE:-eclipse-temurin:8-jre}"
ACTION="${1:-start}"

download_jar() {
  mkdir -p "${BASE_DIR}"
  chmod 700 "${BASE_DIR}"
  if [ ! -s "${JAR}" ]; then
    curl -fL --retry 3 --connect-timeout 15 \
      -o "${JAR}.tmp" \
      "https://github.com/alibaba/Sentinel/releases/download/${VERSION}/sentinel-dashboard-${VERSION}.jar"
    mv "${JAR}.tmp" "${JAR}"
  fi
}

ensure_env() {
  if [ ! -f "${BASE_DIR}/.env" ]; then
    local password
    password="$(openssl rand -base64 32 | tr -d '=+/' | cut -c1-24)"
    cat > "${BASE_DIR}/.env" <<EOF
SENTINEL_DASHBOARD_USERNAME=sentinel
SENTINEL_DASHBOARD_PASSWORD=${password}
EOF
    chmod 600 "${BASE_DIR}/.env"
  fi
}

start() {
  download_jar
  ensure_env
  # shellcheck disable=SC1091
  source "${BASE_DIR}/.env"
  docker rm -f "${NAME}" >/dev/null 2>&1 || true
  docker run -d \
    --name "${NAME}" \
    --restart unless-stopped \
    --memory "${SENTINEL_MEMORY_LIMIT:-512m}" \
    -p "${PORT}:8858" \
    -v "${JAR}:/app/sentinel-dashboard.jar:ro" \
    "${IMAGE}" \
    java -Dserver.port=8858 \
      -Dproject.name=sentinel-dashboard \
      -Dsentinel.dashboard.auth.username="${SENTINEL_DASHBOARD_USERNAME}" \
      -Dsentinel.dashboard.auth.password="${SENTINEL_DASHBOARD_PASSWORD}" \
      -jar /app/sentinel-dashboard.jar
}

case "${ACTION}" in
  start)
    start
    ;;
  restart)
    docker rm -f "${NAME}" >/dev/null 2>&1 || true
    start
    ;;
  stop)
    docker rm -f "${NAME}" >/dev/null 2>&1 || true
    ;;
  status)
    docker ps --filter "name=${NAME}" --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
    ;;
  *)
    echo "Usage: $0 {start|restart|stop|status}" >&2
    exit 2
    ;;
esac
