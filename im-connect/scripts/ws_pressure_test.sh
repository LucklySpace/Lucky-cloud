#!/usr/bin/env bash
set -euo pipefail

CLOUD_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"

print_help() {
  printf '%s\n' \
    '用法: ./scripts/ws_pressure_test.sh [参数]' \
    '' \
    '容量场景示例（生产 proto，注册+心跳，严格验收）:' \
    '  ./scripts/ws_pressure_test.sh --host=10.0.0.10 --port=19000 --ports=8 \' \
    '    --protocol=proto --connections=100000 --rampSeconds=120 --holdSeconds=1800' \
    '' \
    '主要参数:' \
    '  --host --port --ports --path --protocol=json|proto' \
    '  --connections --rampSeconds --holdSeconds --heartbeatIntervalMs' \
    '  --sendRegister=true|false --ioThreads --connectConcurrency --connectTimeoutMs --msgIntervalMs' \
    '  --strict=true|false --minHandshakeSuccessRate=0.995' \
    '  --maxUnexpectedDisconnectRate=0.001' \
    '' \
    '说明: 每台压测机应按 fd/内存实测分配连接；百万验收通常使用 10 台 x 10 万连接。' \
    '      proto 当前覆盖连接/注册/心跳容量场景；消息吞吐场景使用 json。'
}

if [[ "${1:-}" == "--help" || "${1:-}" == "-h" ]]; then
  print_help
  exit 0
fi

MAVEN_ARGS=(
  -q
  -f "${CLOUD_ROOT}/pom.xml"
  -pl im-connect/im-connect-springboot
  -am
  test
  -Dtest=WsLoadTest
  -Dsurefire.failIfNoSpecifiedTests=false
  -Dlt.enabled=true
)

for arg in "$@"; do
  case "$arg" in
    --host=*) MAVEN_ARGS+=("-Dlt.host=${arg#*=}") ;;
    --port=*) MAVEN_ARGS+=("-Dlt.port=${arg#*=}") ;;
    --ports=*) MAVEN_ARGS+=("-Dlt.ports=${arg#*=}") ;;
    --path=*) MAVEN_ARGS+=("-Dlt.path=${arg#*=}") ;;
    --protocol=*) MAVEN_ARGS+=("-Dlt.protocol=${arg#*=}") ;;
    --connections=*) MAVEN_ARGS+=("-Dlt.connections=${arg#*=}") ;;
    --rampSeconds=*) MAVEN_ARGS+=("-Dlt.rampSeconds=${arg#*=}") ;;
    --holdSeconds=*) MAVEN_ARGS+=("-Dlt.holdSeconds=${arg#*=}") ;;
    --heartbeatIntervalMs=*) MAVEN_ARGS+=("-Dlt.heartbeatIntervalMs=${arg#*=}") ;;
    --sendRegister=*) MAVEN_ARGS+=("-Dlt.sendRegister=${arg#*=}") ;;
    --ioThreads=*) MAVEN_ARGS+=("-Dlt.ioThreads=${arg#*=}") ;;
    --connectConcurrency=*) MAVEN_ARGS+=("-Dlt.connectConcurrency=${arg#*=}") ;;
    --connectTimeoutMs=*) MAVEN_ARGS+=("-Dlt.connectTimeoutMs=${arg#*=}") ;;
    --msgIntervalMs=*) MAVEN_ARGS+=("-Dlt.msgIntervalMs=${arg#*=}") ;;
    --handshakeWaitSeconds=*) MAVEN_ARGS+=("-Dlt.handshakeWaitSeconds=${arg#*=}") ;;
    --strict=*) MAVEN_ARGS+=("-Dlt.strict=${arg#*=}") ;;
    --minHandshakeSuccessRate=*) MAVEN_ARGS+=("-Dlt.minHandshakeSuccessRate=${arg#*=}") ;;
    --maxUnexpectedDisconnectRate=*) MAVEN_ARGS+=("-Dlt.maxUnexpectedDisconnectRate=${arg#*=}") ;;
    --userPrefix=*) MAVEN_ARGS+=("-Dlt.userPrefix=${arg#*=}") ;;
    --userBase=*) MAVEN_ARGS+=("-Dlt.userBase=${arg#*=}") ;;
    --userPoolSize=*) MAVEN_ARGS+=("-Dlt.userPoolSize=${arg#*=}") ;;
    *)
      printf '未知参数: %s\n' "$arg" >&2
      print_help >&2
      exit 2
      ;;
  esac
done

if [[ -n "${JAVA_OPTS:-}" ]]; then
  MAVEN_ARGS+=("-DargLine=${JAVA_OPTS}")
fi

exec mvn "${MAVEN_ARGS[@]}"
