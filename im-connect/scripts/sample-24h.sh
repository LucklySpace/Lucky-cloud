#!/usr/bin/env bash
# ============================================================
# 24h 长稳采样器：每 60s 记录服务端 health/RSS/fd/内存到日志
# 用于 30w 长连接 24h 连续测试的泄漏检测（RSS/fd 斜率）
# 用法：setsid bash sample-24h.sh &
# ============================================================
LOG=/opt/lucky-cloud/loadtest/samples-24h.log
echo "# 24h 长稳采样开始 $(date '+%F %T')" >> "$LOG"
while true; do
  ts=$(date '+%F %T')
  h=$(curl -s -m 5 http://127.0.0.1:19000/health 2>/dev/null)
  jpid=$(pgrep -x java | head -1)
  rss=$(grep VmRSS /proc/$jpid/status 2>/dev/null | awk '{print $2}')
  hwm=$(grep VmHWM /proc/$jpid/status 2>/dev/null | awk '{print $2}')
  fds=$(ls /proc/$jpid/fd 2>/dev/null | wc -l)
  mem=$(free -m | awk '/Mem:/{print $3"/"$2}')
  node=$(echo "$h" | grep -oE '"nodeConnections":[0-9]+' | cut -d: -f2)
  q=$(echo "$h" | grep -oE '"heartbeatRefreshQueue":[0-9]+' | cut -d: -f2)
  rej=$(echo "$h" | grep -oE '"heartbeatRefreshRejected":[0-9]+' | cut -d: -f2)
  echo "$ts node=${node:-NA} q=${q:-NA} rej=${rej:-NA} rss=${rss:-NA}kB hwm=${hwm:-NA}kB fds=${fds:-NA} memMB=${mem:-NA}" >> "$LOG"
  sleep 60
done
