#!/bin/bash
# 6h 长稳采样器（B 机）：每 60s 记 health 全字段 + load + RSS → /root/samples-6h.log
# 用法: nohup ./sample-6h.sh > /dev/null 2>&1 &
LOG=/root/samples-6h.log
echo "# 40w 6h 收发消息长稳采样开始 $(date '+%Y-%m-%d %H:%M:%S')" > "$LOG"
while true; do
  TS=$(date '+%Y-%m-%d %H:%M:%S')
  H=$(curl -s -m 5 http://127.0.0.1:19000/health 2>/dev/null)
  NC=$(echo "$H" | grep -oE '"nodeConnections":[0-9]+' | grep -oE '[0-9]+')
  Q=$(echo "$H" | grep -oE '"heartbeatRefreshQueue":[0-9]+' | grep -oE '[0-9]+')
  REJ=$(echo "$H" | grep -oE '"heartbeatRefreshRejected":[0-9]+' | grep -oE '[0-9]+')
  COMP=$(echo "$H" | grep -oE '"heartbeatRefreshCompleted":[0-9]+' | grep -oE '[0-9]+')
  UP=$(echo "$H" | grep -oE '"upstreamForwarded":[0-9]+' | grep -oE '[0-9]+')
  UPF=$(echo "$H" | grep -oE '"upstreamFailed":[0-9]+' | grep -oE '[0-9]+')
  DP=$(echo "$H" | grep -oE '"downlinkPushed":[0-9]+' | grep -oE '[0-9]+')
  DD=$(echo "$H" | grep -oE '"downlinkDropped":[0-9]+' | grep -oE '[0-9]+')
  LD=$(uptime | awk -F'load average:' '{print $2}' | tr -d ' ')
  PID=$(pgrep -x im-connect-rust | head -1)
  RSS=$(grep VmRSS /proc/$PID/status 2>/dev/null | awk '{print $2}')
  echo "$TS node=$NC q=$Q rej=$REJ comp=$COMP up=$UP upfail=$UPF down=$DP ddrop=$DD load=$LD rss=${RSS}kB" >> "$LOG"
  sleep 60
done
