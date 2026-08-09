#!/usr/bin/env bash
# ============================================================
# 单台 40w 稳定验证：10w 快验 → 20w → 30w → 40w 长 hold
# 客户端 = goload (Go 轻量客户端，40w 仅 ~1G 内存，不再有 Java 客户端 26w 上限)
# 服务端 = B 机 10.40.96.3, 10 端口分化 (19000-19009)
# ============================================================
set -uo pipefail
cd /opt/lucky-cloud/loadtest
ulimit -n 600000

levels=("100000 60 120" "200000 120 120" "300000 180 120" "400000 240 600")

for cfg in "${levels[@]}"; do
  read -r conn ramp hold <<< "$cfg"
  echo "===== LEVEL conn=$conn ramp=${ramp}s hold=${hold}s start=$(date +%H:%M:%S) ====="
  ./goload --host 10.40.96.3 --base-port 19000 --ports 10 \
    --connections "$conn" --ramp-seconds "$ramp" --hold-seconds "$hold" \
    --heartbeat-ms 20000 --connect-concurrency 1024 \
    --report-interval 5 2>&1 | tail -25
  echo "===== LEVEL conn=$conn done=$(date +%H:%M:%S) ====="
  sleep 90
done
echo "===== ALL LEVELS DONE ====="
