#!/usr/bin/env bash
# ============================================================
# 40w 目标极限测试：10w 快验 → 30w → 40w 长 hold 验证稳定
# 客户端优化：-Xmx4g（26w 上限的主因是堆） + io-threads 4 + ramp 180s 平缓
# ============================================================
set -uo pipefail
cd /opt/lucky-cloud/loadtest
ulimit -n 600000

levels=("100000 60 60" "300000 180 180" "400000 240 600")

for cfg in "${levels[@]}"; do
  read -r conn ramp hold <<< "$cfg"
  echo "===== LEVEL conn=$conn ramp=${ramp}s hold=${hold}s start=$(date +%H:%M:%S) ====="
  java -Xms1g -Xmx4g -XX:MaxDirectMemorySize=512m -jar im-connect-loadtest.jar \
    --host 10.40.96.3 --base-port 19000 --ports 10 \
    --connections "$conn" --ramp-seconds "$ramp" --hold-seconds "$hold" \
    --heartbeat-ms 20000 --connect-concurrency 1024 --io-threads 4 \
    --max-handshake-wait-sec 300 2>&1 | tail -14
  echo "===== LEVEL conn=$conn done=$(date +%H:%M:%S) ====="
  sleep 60
done
echo "===== ALL LEVELS DONE ====="
