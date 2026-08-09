#!/usr/bin/env bash
# ============================================================
# 服务端（im-connect 节点）内核调优脚本
# 适用：B 机 66.42.60.74（内网 10.40.96.3），im 服务全部 host 网络模式，
#       故本机 net.* 参数对容器内 Netty 直接生效。
# 目标：单节点承载 10w+ 长连接。
# 用法：sudo bash server-tune.sh        （幂等，可重复执行）
# 回滚：sudo bash server-tune.sh --restore
# ============================================================
set -euo pipefail

BACKUP_FILE="/etc/sysctl.d/99-im-connect-backup.conf"

# ---------- 参数：是否回滚 ----------
if [[ "${1:-}" == "--restore" ]]; then
  if [[ -f "$BACKUP_FILE" ]]; then
    sysctl -f "$BACKUP_FILE" >/dev/null 2>&1 || true
    echo "[restore] 已从 $BACKUP_FILE 恢复 sysctl"
  else
    echo "[restore] 无备份文件，跳过"
  fi
  exit 0
fi

# ---------- 备份当前值（首次执行时） ----------
if [[ ! -f "$BACKUP_FILE" ]]; then
  for key in fs.file-max fs.nr_open net.core.somaxconn net.core.netdev_max_backlog \
             net.ipv4.tcp_max_syn_backlog net.ipv4.tcp_syncookies net.ipv4.tcp_synack_retries \
             net.ipv4.tcp_tw_reuse net.ipv4.tcp_fin_timeout net.ipv4.tcp_max_tw_buckets \
             net.core.rmem_max net.core.wmem_max net.ipv4.tcp_rmem net.ipv4.tcp_wmem \
             net.ipv4.tcp_mem net.ipv4.tcp_keepalive_time net.ipv4.tcp_keepalive_intvl \
             net.ipv4.tcp_keepalive_probes net.ipv4.tcp_slow_start_after_idle \
             net.ipv4.tcp_abort_on_overflow vm.max_map_count; do
    val=$(sysctl -n "$key" 2>/dev/null || true)
    [[ -n "$val" ]] && echo "$key = $val" >> "$BACKUP_FILE"
  done
  echo "[info] 已备份原值到 $BACKUP_FILE"
fi

apply() { # key value ... 注释
  local key="$1" val="$2"; shift 2
  sysctl -w "$key=$val" >/dev/null
  echo "[ok] $key = $val   # $*"
}

echo "===== 服务端内核调优（10w 连接目标） ====="

# ---------- 1. 文件描述符 ----------
# fs.file-max：系统全局 fd 上限。10w 连接本身 10w fd，加上 Redis/Kafka/Postgres 客户端、
#   日志文件、健康检查等，预留 10 倍余量，避免 fd 耗尽导致 accept 失败（EMFILE 雪崩）。
apply fs.file-max 1048576 "系统级 fd 上限：10w 连接+依赖客户端+日志，预留 10 倍余量"
# fs.nr_open：单进程 fd 硬上限（ulimit -Hn 的帽）。必须 >= 容器/进程要打开的 fd 数，
#   否则容器里 ulimit nofile 设再大也白搭。
apply fs.nr_open 1048576 "单进程 fd 硬上限，须>=容器 nofile 目标"

# ---------- 2. accept 队列（建连风暴的关键） ----------
# net.core.somaxconn：listen() backlog 的内核上限。Netty 配了 SO_BACKLOG=65535，
#   内核实际取 min(backlog, somaxconn)，somaxconn 不放开则队列被截断，突发建连时握手排队/失败。
apply net.core.somaxconn 65535 "listen backlog 内核上限，须>=Netty SO_BACKLOG(65535)"
# net.core.netdev_max_backlog：网卡收包队列。VPC 内网 10w 建连风暴时，单队列瞬时积压
#   超过默认 1000 会开始丢包，触发 TCP 重传、放大建连延迟。
apply net.core.netdev_max_backlog 65535 "网卡收包队列：防建连风暴丢包"
# net.ipv4.tcp_max_syn_backlog：SYN 半连接队列。accept 队列满时 SYN 先在这里排队；
#   10w 连接按 30-60s 爬坡 ≈ 2-3k SYN/s，默认 1024 会被打满导致 SYN 被丢弃、客户端超时。
apply net.ipv4.tcp_max_syn_backlog 65535 "SYN 半连接队列：防爬坡期 SYN 丢弃"
# net.ipv4.tcp_syncookies：SYN Cookie。队列满时内核自动转 cookie 模式保连接建立，
#   极端风暴下服务不挂；代价是略增 CPU，4 核机器可接受。
apply net.ipv4.tcp_syncookies 1 "SYN Cookie：极端风暴兜底"
# net.ipv4.tcp_synack_retries：SYN-ACK 重试次数。VPC 内网丢包率极低，重试 2 次足够，
#   缩短半连接占用时间，避免积压大量 pending 连接占用内存。
apply net.ipv4.tcp_synack_retries 2 "SYN-ACK 重试：VPC 内网低丢包，2 次足够"

# ---------- 3. 连接回收 ----------
# net.ipv4.tcp_tw_reuse：允许复用 TIME_WAIT 状态的源端口。服务端主动断开（踢人/超时/运维重启）
#   会产生大量 TIME_WAIT；不复用的话源端口 2*MSL 内被占用，新连接可能无端口可用。
apply net.ipv4.tcp_tw_reuse 1 "TIME_WAIT 源端口复用：防主动断开后端口枯竭"
# net.ipv4.tcp_fin_timeout：FIN_WAIT_2 超时。异常断开（客户端拔线/网络闪断）后快速回收，
#   否则每个僵尸连接占一个 socket 直到 60s 默认超时，10w 级下内存/表项持续堆积。
apply net.ipv4.tcp_fin_timeout 15 "FIN_WAIT_2 超时：异常断开快速回收"
# net.ipv4.tcp_max_tw_buckets：TIME_WAIT 表项上限。超过时内核提前回收最老表项，
#   防止 TIME_WAIT 表无限增长吃掉内存（每项约 256B-1KB）。
apply net.ipv4.tcp_max_tw_buckets 262144 "TIME_WAIT 表项上限：防无限增长"

# ---------- 4. 每连接收发缓冲（内存大头，10w 连接下最关键） ----------
# 默认 tcp_rmem/wmem ≈ 128KB+ 每方向，10w 连接 = 25GB+ 虚拟内存，实际 RSS 也被推高。
# IM 长连接以空闲+心跳小包为主，16KB-64KB 收发缓冲绰绰有余；上限留 256KB 吸收突发推送。
apply net.core.rmem_max 262144 "接收缓冲硬上限 256KB（默认 6MB，10w 连接内存大头）"
apply net.core.wmem_max 262144 "发送缓冲硬上限 256KB"
apply net.ipv4.tcp_rmem "4096 16384 262144" "tcp 接收缓冲 min/默认/max：默认 16KB，小包场景足够"
apply net.ipv4.tcp_wmem "4096 16384 262144" "tcp 发送缓冲 min/默认/max"
# net.ipv4.tcp_mem：内核 socket 内存总预算（单位：内存页 4KB）。
#   131072 页=512MB（压力下限）、174762=682MB、262144=1GB（上限）。10w 连接
#   × 每连接 ~2-4KB 实际缓冲 ≈ 200-400MB，1GB 预算留足突发与重传余量。
apply net.ipv4.tcp_mem "131072 174762 262144" "内核 socket 内存总预算 512M-1G（页为单位）"

# ---------- 5. 内核 keepalive 兜底（Netty 已开 SO_KEEPALIVE） ----------
# 应用层心跳(20s)为主，内核 keepalive 只是兜底：探测半开连接（对端宕机/路由黑洞），
# 避免死连接永久占 fd/内存。300s 空闲才开始探测，不影响正常心跳流量。
apply net.ipv4.tcp_keepalive_time 300 "keepalive 空闲 5 分钟起探（应用层心跳已覆盖）"
apply net.ipv4.tcp_keepalive_intvl 30 "keepalive 探测间隔 30s"
apply net.ipv4.tcp_keepalive_probes 3 "3 次无响应判死，共约 90s"

# ---------- 6. 延迟 ----------
# tcp_slow_start_after_idle：空闲长连接恢复发送时不重新走慢启动。
#   心跳/消息的即时性优先，避免空闲 30s 后第一条消息要等 RTT 翻倍才发完。
apply net.ipv4.tcp_slow_start_after_idle 0 "空闲连接恢复不重走慢启动：首包延迟低"

# ---------- 7. 其他 ----------
# tcp_abort_on_overflow：accept 队列满时保持默认(0)=丢弃 ACK 让客户端重试，
#   而不是 RST 直接断开。防止风暴期出现大面积断连雪崩。
apply net.ipv4.tcp_abort_on_overflow 0 "accept 满时丢包重试而非 RST 断连"
# vm.max_map_count：进程内存映射区数量上限。JVM/NIO/direct buffer 在 10w 连接下
#   映射段增多，默认 65530 可能触顶导致 mmap 失败。
apply vm.max_map_count 655300 "内存映射区上限：JVM/direct buffer 安全余量"

echo ""
echo "===== 完成。验证：sysctl fs.file-max net.core.somaxmax net.ipv4.tcp_rmem ====="
echo "提示：容器 nofile 需同步放大（compose ulimits 或 docker update --ulimit nofile=262144:262144）"
