#!/usr/bin/env bash
# ============================================================
# 分档爬坡压测（1w → 3w → 5w → 10w），供每连接内存回归
# 每档：建连爬坡 → 稳态 hold → 断开 → 休息 45s（TIME_WAIT 回收）
# 日志：每档独立 tee 到 /opt/lucky-cloud/loadtest/logs/
# ============================================================
set -uo pipefail
cd /opt/lucky-cloud/loadtest

phases=("10000 30 120" "30000 45 120" "50000 60 120" "100000 90 300")

for cfg in "${phases[@]}"; do
  read -r conn ramp hold <<< "$cfg"
  echo "===== PHASE conn=$conn ramp=${ramp}s hold=${hold}s start=$(date +%H:%M:%S) ====="
  LOAD_CONNECTIONS=$conn LOAD_RAMP_SECONDS=$ramp LOAD_HOLD_SECONDS=$hold \
    bash run-load.sh --ports 10 2>&1 | tail -22
  echo "===== PHASE conn=$conn done=$(date +%H:%M:%S) ====="
  sleep 45
done
echo "===== ALL PHASES DONE $(date +%H:%M:%S) ====="
