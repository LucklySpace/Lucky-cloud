#!/usr/bin/env bash
# ============================================================
# 30w 长连接稳定压测脚本（实测验证版：断开 0）
# 适用：压测机 A 机（10.40.96.4），目标服务端 10.40.96.3（10 端口分化）
#
# 用法：bash run-30w-stability.sh [hold秒数]
# 默认：30w 连接 / ramp 1200s（250/s 平缓建连）/ hold 600s / 心跳 15s / proto
# ============================================================
set -uo pipefail
cd /opt/lucky-cloud/loadtest

HOLD="${1:-600}"
CONNECTIONS="${LOAD_CONNECTIONS:-300000}"
RAMP="${LOAD_RAMP_SECONDS:-300}"
HEARTBEAT_MS="${LOAD_HEARTBEAT_MS:-15000}"
SERVER="${LOAD_HOST:-10.40.96.3}"
PORTS=10

ulimit -n 600000

echo "===== 30w 稳定压测 ====="
echo "目标=${CONNECTIONS} ramp=${RAMP}s hold=${HOLD}s 心跳=${HEARTBEAT_MS}ms 端口=${PORTS} 协议=proto"
echo "开始: $(date +%H:%M:%S)"

./goload \
  --host "$SERVER" \
  --base-port 19000 \
  --ports "$PORTS" \
  --connections "$CONNECTIONS" \
  --ramp-seconds "$RAMP" \
  --hold-seconds "$HOLD" \
  --heartbeat-ms "$HEARTBEAT_MS" \
  --protocol proto \
  --connect-concurrency 1024 \
  --report-interval 10 2>&1 | tee "/tmp/goload-30w-$(date +%m%d-%H%M%S).log"

echo "结束: $(date +%H:%M:%S)"
echo "===== 通过标准 ====="
echo "  - 在线 >= 299,000（断开 < 0.5%）"
echo "  - hold 期断开不再增长（= 稳定）"
echo "  - 服务端 health: heartbeatRefreshQueue 不持续增长、Rejected=0"
echo "  - 服务端内存余量 >= 1G（free available）"
