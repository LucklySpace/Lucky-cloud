#!/usr/bin/env bash
# ============================================================
# 压测机部署脚本 —— 4C8G 单机 30w 长连接压测（实测验证版）
# 适用：压测机（如 A 机 139.180.139.212 / VPC 10.40.96.4，兼跑依赖容器）
# 实测基线：goload 客户端 30w 连接，0 建连失败
#
# 用法：
#   bash deploy-loader-30w.sh              # 内核调优（幂等）
#   bash deploy-loader-30w.sh --restore    # 回滚内核参数
#
# 前置：
#   1. goload 二进制已在 /opt/lucky-cloud/loadtest/goload
#      （源码：im-connect-loadtest/goload/main.go，交叉编译见文档）
#   2. 服务端已按 deploy-connect-30w.sh 部署
# ============================================================
set -euo pipefail

BACKUP_FILE="/etc/sysctl.d/99-im-loader-30w-backup.conf"
CONNTRACK_CONF="/etc/sysctl.d/99-im-loader-conntrack.conf"

if [[ "${1:-}" == "--restore" ]]; then
  if [[ -f "$BACKUP_FILE" ]]; then sysctl -f "$BACKUP_FILE" >/dev/null 2>&1 || true; echo "[restore] 已恢复 sysctl 原值"; fi
  exit 0
fi

if [[ ! -f "$BACKUP_FILE" ]]; then
  for key in net.netfilter.nf_conntrack_max net.ipv4.tcp_fin_timeout net.ipv4.tcp_tw_reuse \
             net.ipv4.ip_local_port_range fs.file-max fs.nr_open vm.max_map_count; do
    val=$(sysctl -n "$key" 2>/dev/null || true)
    [[ -n "$val" ]] && echo "$key = $val" >> "$BACKUP_FILE"
  done
  echo "[info] 已备份 sysctl 原值到 $BACKUP_FILE"
fi

apply() { local key="$1" val="$2"; shift 2
  sysctl -w "$key=$val" >/dev/null; echo "[ok] $key = $val   # $*"; }

echo "===== 压测机内核调优（30w 建连） ====="

# ★★★ 关键：conntrack 表。压测机 30w 出站连接全部进 conntrack，
# 默认 262144 会打满 → 新 SYN 被静默丢弃 → 建连卡在 26.2w。
# 实测 Java 客户端 262,123 / Go 客户端 262,130 —— 都是这个限制。
apply net.netfilter.nf_conntrack_max 3000000 "conntrack 表上限（30w 出站连接 + 余量）"
if [[ -w /sys/module/nf_conntrack/parameters/hashsize ]]; then
  echo 524288 > /sys/module/nf_conntrack/parameters/hashsize
  echo "[ok] nf_conntrack hashsize = 524288"
fi
cat > "$CONNTRACK_CONF" <<EOF
net.netfilter.nf_conntrack_max=3000000
net.netfilter.nf_conntrack_buckets=524288
EOF

# TIME_WAIT：档间 30w 连接断开后快速回收，避免影响下一档源端口
apply net.ipv4.tcp_fin_timeout 15 "FIN 等待缩短（档间快速回收）"
apply net.ipv4.tcp_tw_reuse 1 "TIME_WAIT 端口复用"

# 源端口池：默认 1024-65535（6.4w/端口）配合服务端 10 端口分化 → 64w 上限，够用
echo "[ok] ip_local_port_range = $(cat /proc/sys/net/ipv4/ip_local_port_range)   # 6.4w 源端口 × 10 服务端口 = 64w 容量"

apply fs.file-max 1048576 "fd 上限"
apply fs.nr_open 1048576 "单进程 fd 硬上限"
apply vm.max_map_count 1048576 "内存映射上限"

echo "===== 压测机环境检查 ====="
LOAD_DIR=/opt/lucky-cloud/loadtest
if [[ ! -x "$LOAD_DIR/goload" ]]; then
  echo "[警告] 缺少 $LOAD_DIR/goload（Go 轻量压测客户端）"
  echo "        源码: im-connect-loadtest/goload/main.go"
  echo "        编译: GO111MODULE=off GOOS=linux GOARCH=amd64 CGO_ENABLED=0 go build -o goload main.go"
else
  echo "[ok] goload 就绪"
fi

echo "[完成] 压测机准备完成。压测命令见 run-30w-stability.sh"
