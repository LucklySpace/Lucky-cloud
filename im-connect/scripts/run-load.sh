#!/usr/bin/env bash
# ============================================================
# 压测机运行脚本：docker 内跑 im-connect-loadtest fat jar
# 适用：A 机 139.180.139.212（内网 10.40.96.4）
# 前置：
#   1. 已在 A 机执行 loader-tune.sh
#   2. jar 已上传到 /opt/lucky-cloud/loadtest/im-connect-loadtest.jar
#   3. 服务端 im-connect 已按 deploy-connect.sh 部署（10 端口 + json）
# 用法：
#   bash run-load.sh   # 默认 10w 连接压测
#   bash run-load.sh --connections 10000 --hold-seconds 60   # 自定义参数透传
# 输出：实时监控行 + 最终报告，同时 tee 到 load-<ts>.log
# ============================================================
set -euo pipefail

JAR_DIR=/opt/lucky-cloud/loadtest
JAR="${JAR_DIR}/im-connect-loadtest.jar"
LOG_DIR="${JAR_DIR}/logs"
mkdir -p "$LOG_DIR"
LOG="${LOG_DIR}/load-$(date +%m%d-%H%M%S).log"

[[ -f "$JAR" ]] || { echo "[错误] 缺少 $JAR，先 scp 上传" >&2; exit 1; }

echo "[info] 输出日志: $LOG"

docker run --rm --network host \
  --memory 3g \
  --ulimit nofile=200000:200000 \
  -v "${JAR}:/app/loadtest.jar:ro" \
  eclipse-temurin:21-jre \
  java -Xms512m -Xmx2048m -XX:MaxDirectMemorySize=512m -XX:+UseG1GC \
    -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath="${LOG_DIR}" \
    -jar /app/loadtest.jar \
    --host "${LOAD_HOST:-10.40.96.3}" \
    --base-port "${LOAD_BASE_PORT:-19000}" \
    --ports "${LOAD_PORTS:-10}" \
    --connections "${LOAD_CONNECTIONS:-100000}" \
    --ramp-seconds "${LOAD_RAMP_SECONDS:-60}" \
    --hold-seconds "${LOAD_HOLD_SECONDS:-300}" \
    --heartbeat-ms "${LOAD_HEARTBEAT_MS:-20000}" \
    --connect-concurrency "${LOAD_CONNECT_CONCURRENCY:-1024}" \
    --connect-timeout-ms 10000 \
    --max-handshake-wait-sec 300 \
    "$@" 2>&1 | tee "$LOG"
