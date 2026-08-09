#!/usr/bin/env bash
# ============================================================
# 24h 长稳采样器（B 机）：每 60s 记录 连接数/RSS/峰值RSS/fd数/TIME_WAIT/内存
# 用途：24h 长稳期间监测内存泄漏(fd/RSS 是否线性增长)、连接稳定性
# 输出：/tmp/stability-samples.log（追加）
# 用法：nohup bash sample-stability.sh &   （kill 结束）
# ============================================================
CID=lucky-im-connect
LOG=/tmp/stability-samples.log

echo "# ts conn rss_kb hwm_kb fds timewait mem_used_mb mem_avail_mb" >> "$LOG"

while true; do
  TS=$(date +%H:%M:%S)
  CONN=$(ss -tn state established 2>/dev/null | grep -c ":1900")
  RSS=$(docker exec "$CID" sh -c 'grep VmRSS /proc/1/status' 2>/dev/null | awk '{print $2}')
  HWM=$(docker exec "$CID" sh -c 'grep VmHWM /proc/1/status' 2>/dev/null | awk '{print $2}')
  FDS=$(docker exec "$CID" sh -c 'ls /proc/1/fd 2>/dev/null | wc -l')
  TW=$(ss -tan 2>/dev/null | grep -c TIME_WAIT)
  MEM=$(free -m | awk '/^Mem:/{print $3" "$7}')
  echo "$TS conn=$CONN rss_kb=$RSS hwm_kb=$HWM fds=$FDS timewait=$TW mem=$MEM" >> "$LOG"
  sleep 60
done
