#!/usr/bin/env bash
# ============================================================
# 压测机（load generator）内核调优脚本
# 适用：A 机 139.180.139.212（内网 10.40.96.4）。
#       注意：A 机同时是 im-connect 的依赖宿主（Redis/Kafka/PG/Nacos/MinIO），
#       本脚本刻意不对 tcp_rmem/wmem 压太狠，避免影响 Kafka/Redis 吞吐。
# 目标：单机发起 10w WebSocket 连接（源端口 6.4w × 服务端 10 端口分化）。
# 用法：sudo bash loader-tune.sh        （幂等，可重复执行）
# 回滚：sudo bash loader-tune.sh --restore
# ============================================================
set -euo pipefail

BACKUP_FILE="/etc/sysctl.d/99-im-loadtest-backup.conf"

if [[ "${1:-}" == "--restore" ]]; then
  if [[ -f "$BACKUP_FILE" ]]; then
    sysctl -f "$BACKUP_FILE" >/dev/null 2>&1 || true
    echo "[restore] 已从 $BACKUP_FILE 恢复 sysctl"
  else
    echo "[restore] 无备份文件，跳过"
  fi
  exit 0
fi

if [[ ! -f "$BACKUP_FILE" ]]; then
  for key in fs.file-max fs.nr_open net.ipv4.ip_local_port_range net.ipv4.tcp_tw_reuse \
             net.ipv4.tcp_fin_timeout net.ipv4.tcp_max_tw_buckets net.ipv4.tcp_syn_retries \
             net.core.rmem_max net.core.wmem_max net.core.netdev_max_backlog \
             net.ipv4.tcp_slow_start_after_idle; do
    val=$(sysctl -n "$key" 2>/dev/null || true)
    [[ -n "$val" ]] && echo "$key = $val" >> "$BACKUP_FILE"
  done
  echo "[info] 已备份原值到 $BACKUP_FILE"
fi

apply() {
  local key="$1" val="$2"; shift 2
  sysctl -w "$key=$val" >/dev/null
  echo "[ok] $key = $val   # $*"
}

echo "===== 压测机内核调优（10w 连接目标） ====="

# ---------- 1. 源端口范围（10w 连接的第一前提） ----------
# 默认 ip_local_port_range=32768-60999，只有 ~2.8w 个可用源端口，
# 单源 IP → 单目标端口最多 ~2.8w 连接（受此限制）。
# 扩到 1024-65535 ≈ 6.4w 源端口；配合服务端多端口监听（10 端口），
# 四元组 (srcIP, srcPort, dstIP, dstPort) 中 dstPort 分化，源端口可复用，
# 单压测机即可打满 10w 连接。
apply net.ipv4.ip_local_port_range "1024 65535" "源端口池 6.4w：多目标端口分化后支撑 10w 连接"

# ---------- 2. 文件描述符 ----------
apply fs.file-max 1048576 "系统级 fd 上限：压测客户端 10w fd + 依赖容器"
apply fs.nr_open 1048576 "单进程 fd 硬上限：须>=压测进程 nofile"

# ---------- 3. 连接回收（压测结束/重跑时大量 close） ----------
apply net.ipv4.tcp_tw_reuse 1 "TIME_WAIT 源端口复用：压测轮次间端口快速回池"
apply net.ipv4.tcp_fin_timeout 15 "FIN_WAIT_2 快速回收"
apply net.ipv4.tcp_max_tw_buckets 262144 "TIME_WAIT 表项上限"
# tcp_syn_retries：SYN 重试 2 次。目标服务端就在 VPC 内网，丢包极低；
# 失败快速返回，便于统计 connectFail 而不是卡在重试上。
apply net.ipv4.tcp_syn_retries 2 "SYN 重试 2 次：内网低丢包，失败快速返回"

# ---------- 4. 缓冲（保守：A 机还跑 Kafka/Redis，别压太狠） ----------
# 压测客户端已显式设置 SO_RCVBUF/SO_SNDBUF=16KB（见 ConnectLoadTest），
# 这里只把内核硬上限从 6MB 收到 1MB，防异常膨胀；不动 tcp_rmem/wmem 默认值，
# 避免影响 Kafka 大吞吐传输。
apply net.core.rmem_max 1048576 "接收缓冲硬上限 1MB（客户端已显式 16KB，此处仅防膨胀）"
apply net.core.wmem_max 1048576 "发送缓冲硬上限 1MB"

# ---------- 5. 网卡队列 ----------
apply net.core.netdev_max_backlog 65535 "网卡收包队列：建连风暴防丢包"

# ---------- 6. 延迟 ----------
apply net.ipv4.tcp_slow_start_after_idle 0 "空闲连接恢复不重走慢启动"

echo ""
echo "===== 完成。验证：sysctl net.ipv4.ip_local_port_range ====="
echo "提示：压测进程（docker run）需 --ulimit nofile=200000:200000"
