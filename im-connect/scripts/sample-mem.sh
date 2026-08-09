#!/usr/bin/env bash
# ============================================================
# 服务端内存采样（与压测并行）：每 10s 记录一行到 /tmp/mem-samples.log
# 字段：时间 连接数(established:1900x) RSS(kB) 峰值RSS(kB) cgroup内存(字节)
# 用法：nohup bash sample-mem.sh &    （kill 结束）
# 注意：eclipse-temurin:21-jre 无 jcmd/jstat，JVM 堆用 RSS 近似（容器内只有 java 进程）
# ============================================================
CID=lucky-im-connect
LOG=/tmp/mem-samples.log
CGPATH="/sys/fs/cgroup/docker-$(docker inspect -f '{{.Id}}' "$CID").scope/memory.current"

echo "# ts conn rss_kb hwm_kb cgroup_bytes" > "$LOG"

while true; do
  TS=$(date +%H:%M:%S)
  CONN=$(ss -tn state established 2>/dev/null | grep -c ":1900")
  RSS=$(docker exec "$CID" sh -c 'grep VmRSS /proc/1/status' 2>/dev/null | awk '{print $2}')
  HWM=$(docker exec "$CID" sh -c 'grep VmHWM /proc/1/status' 2>/dev/null | awk '{print $2}')
  CGROUP=$(cat "$CGPATH" 2>/dev/null || echo "-")
  echo "$TS conn=$CONN rss_kb=$RSS hwm_kb=$HWM cgroup=$CGROUP" >> "$LOG"
  sleep 10
done
