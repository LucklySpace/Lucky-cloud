#!/usr/bin/env bash
# ============================================================
# im-connect 服务端部署脚本 —— 4C8G 单机 30w 长连接（实测验证版）
# 适用：服务端节点（如 B 机 66.42.60.74 / VPC 10.40.96.3）
# 实测基线：30w 连接 hold 600s，断开 0，续期队列 0 积压 0 拒绝
#
# 用法：
#   bash deploy-connect-30w.sh              # 内核调优 + 启动服务（幂等）
#   bash deploy-connect-30w.sh --tune-only  # 仅内核调优，不启动
#   bash deploy-connect-30w.sh --restore    # 回滚内核参数（不停止服务）
#
# 前置依赖（压测机 A 机上的容器）：Redis/Kafka/Nacos，地址通过环境变量注入
#   IM_REDIS_PASSWORD  Redis 密码（必填）
#   NACOS_ADDR         Nacos 地址，默认 10.40.96.4:8848
#   REDIS_HOST         默认 10.40.96.4
# ============================================================
set -euo pipefail

APP_DIR="/opt/lucky-cloud/apps/im-connect"
BACKUP_FILE="/etc/sysctl.d/99-im-connect-30w-backup.conf"
CONNTRACK_CONF="/etc/sysctl.d/99-im-connect-conntrack.conf"

# ---------- 参数 ----------
TUNE_ONLY=0
if [[ "${1:-}" == "--tune-only" ]]; then TUNE_ONLY=1; fi
if [[ "${1:-}" == "--restore" ]]; then
  if [[ -f "$BACKUP_FILE" ]]; then sysctl -f "$BACKUP_FILE" >/dev/null 2>&1 || true; echo "[restore] 已恢复 sysctl 原值"; fi
  echo "[restore] 完成（服务未停止，如需停止：pkill -9 -f \"app[.]jar\"）"
  exit 0
fi

# ---------- 依赖参数 ----------
IM_REDIS_PASSWORD="${IM_REDIS_PASSWORD:?请设置 IM_REDIS_PASSWORD 环境变量}"
REDIS_HOST="${REDIS_HOST:-10.40.96.4}"
NACOS_ADDR="${NACOS_ADDR:-10.40.96.4:8848}"
KAFKA_ADDR="${KAFKA_ADDR:-10.40.96.4:9092}"
NACOS_NAMESPACE="${NACOS_NAMESPACE:-dev}"

# ---------- 1. 内核调优 ----------
# 备份原值（首次）
if [[ ! -f "$BACKUP_FILE" ]]; then
  for key in fs.file-max fs.nr_open net.core.somaxconn net.core.netdev_max_backlog \
             net.ipv4.tcp_max_syn_backlog net.ipv4.tcp_syncookies net.ipv4.tcp_tw_reuse \
             net.ipv4.tcp_fin_timeout net.ipv4.tcp_rmem net.ipv4.tcp_wmem net.ipv4.tcp_mem \
             net.ipv4.tcp_slow_start_after_idle net.ipv4.tcp_keepalive_time \
             net.netfilter.nf_conntrack_max vm.max_map_count; do
    val=$(sysctl -n "$key" 2>/dev/null || true)
    [[ -n "$val" ]] && echo "$key = $val" >> "$BACKUP_FILE"
  done
  echo "[info] 已备份 sysctl 原值到 $BACKUP_FILE"
fi

apply() { local key="$1" val="$2"; shift 2
  sysctl -w "$key=$val" >/dev/null; echo "[ok] $key = $val   # $*"; }

echo "===== [1/3] 服务端内核调优（30w 长连接） ====="

# fd：30w 连接 + 依赖客户端 + 日志，预留 3 倍以上余量
apply fs.file-max 1048576 "系统级 fd 上限（30w 连接 + 依赖）"
apply fs.nr_open 1048576 "单进程 fd 硬上限"

# accept 队列：建连风暴关键。Netty SO_BACKLOG=65535，somaxconn 必须 >= 它
apply net.core.somaxconn 65535 "listen backlog 内核上限"
apply net.core.netdev_max_backlog 65535 "网卡收包队列"
apply net.ipv4.tcp_max_syn_backlog 65535 "SYN 队列（建连风暴防丢 SYN）"
apply net.ipv4.tcp_syncookies 1 "SYN flood 保护"

# TIME_WAIT 快速回收：压测档间断开 30w 连接后快速释放
apply net.ipv4.tcp_tw_reuse 1 "TIME_WAIT 端口复用"
apply net.ipv4.tcp_fin_timeout 15 "FIN 等待缩短"

# 每连接内核缓冲：长连接小包场景，默认 128KB×2 会让 30w 连接虚拟内存爆炸。
# 上限 65536 已够 IM 报文数十倍余量，动态区间收窄到 8KB 起步（实测 30w 稳定）
apply net.ipv4.tcp_rmem "4096 8192 65536" "读缓冲（长连接小包：收窄动态区间）"
apply net.ipv4.tcp_wmem "4096 8192 65536" "写缓冲"
apply net.ipv4.tcp_mem "131072 174762 262144" "TCP 全局内存页上限"

apply net.ipv4.tcp_slow_start_after_idle 0 "空闲连接不降速（心跳链路延迟敏感）"
apply net.ipv4.tcp_keepalive_time 300 "TCP keepalive（兜底清理半开连接）"

# ★★★ 关键：conntrack 表。默认 262144，30w 连接 + 系统连接会打满，
# 打满后新 SYN 被静默丢弃 → 客户端建连卡在 26.2w（实测 Java/Go 客户端同此上限）。
apply net.netfilter.nf_conntrack_max 3000000 "conntrack 表上限（30w 连接 + 余量）"
if [[ -w /sys/module/nf_conntrack/parameters/hashsize ]]; then
  echo 524288 > /sys/module/nf_conntrack/parameters/hashsize
  echo "[ok] nf_conntrack hashsize = 524288   # 哈希桶（减少冲突，与 max 匹配）"
fi
# conntrack 参数持久化
cat > "$CONNTRACK_CONF" <<EOF
net.netfilter.nf_conntrack_max=3000000
net.netfilter.nf_conntrack_buckets=524288
EOF

apply vm.max_map_count 1048576 "内存映射上限"

echo "===== [2/3] 服务端启动 ====="
if [[ "$TUNE_ONLY" == "1" ]]; then echo "[tune-only] 跳过启动"; exit 0; fi

mkdir -p "$APP_DIR"
if [[ ! -f "$APP_DIR/app.jar" ]]; then
  echo "[错误] 缺少 $APP_DIR/app.jar，请先上传 im-connect-springboot fat jar" >&2
  exit 1
fi

# 启动前先停旧实例（分步执行，避免 pkill 匹配到本 shell）
pkill -9 -f "app[.]jar" 2>/dev/null || true
sleep 3

cd "$APP_DIR" && setsid env \
  NACOS_SERVER_ADDR="$NACOS_ADDR" NACOS_ADDR="$NACOS_ADDR" \
  NACOS_NAMESPACE="$NACOS_NAMESPACE" NACOS_CONFIG_GROUP=DEFAULT_GROUP \
  java -Xms2g -Xmx3g -XX:MaxDirectMemorySize=1g -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=200 -XX:ParallelGCThreads=4 -XX:ConcGCThreads=2 \
    -XX:G1HeapRegionSize=2m \
    -jar app.jar \
    --spring.profiles.active=prod \
    --spring.config.import=optional:classpath:/nonexistent.yml \
    --spring.cloud.sentinel.enabled=false \
    --spring.data.redis.host="$REDIS_HOST" --spring.data.redis.port=6379 \
    --spring.data.redis.password="$IM_REDIS_PASSWORD" \
    --spring.kafka.bootstrap-servers="$KAFKA_ADDR" \
    --server.port=18084 \
    --lucky.im.connect.netty.protocol=proto \
    --lucky.im.connect.netty.websocket.path=/im \
    --lucky.im.connect.netty.websocket.port[0]=19000 \
    --lucky.im.connect.netty.websocket.port[1]=19001 \
    --lucky.im.connect.netty.websocket.port[2]=19002 \
    --lucky.im.connect.netty.websocket.port[3]=19003 \
    --lucky.im.connect.netty.websocket.port[4]=19004 \
    --lucky.im.connect.netty.websocket.port[5]=19005 \
    --lucky.im.connect.netty.websocket.port[6]=19006 \
    --lucky.im.connect.netty.websocket.port[7]=19007 \
    --lucky.im.connect.netty.websocket.port[8]=19008 \
    --lucky.im.connect.netty.websocket.port[9]=19009 \
    --lucky.im.connect.netty.boss-thread-size=4 \
    --lucky.im.connect.netty.work-thread-size=16 \
    --lucky.im.connect.netty.so-backlog=65535 \
    --lucky.im.connect.netty.receive-allocator-initial-bytes=256 \
    --lucky.im.connect.netty.receive-allocator-max-bytes=4096 \
    --lucky.im.connect.netty.write-buffer-low-water-mark=16384 \
    --lucky.im.connect.netty.write-buffer-high-water-mark=32768 \
    --lucky.im.connect.netty.max-connections=500000 \
    --lucky.im.connect.netty.capacity-preflight-enabled=true \
    --lucky.im.connect.netty.estimated-heap-bytes-per-connection=4096 \
    --lucky.im.connect.netty.capacity-reserved-heap-bytes=1073741824 \
    --lucky.im.connect.netty.heartbeat-refresh-batch-size=30000 \
    --lucky.im.connect.netty.heartbeat-refresh-flush-interval-ms=200 \
    --lucky.im.connect.netty.heart-beat-time=60000 \
    --lucky.im.connect.device-change-notify-enabled="${IM_DEVICE_NOTIFY_ENABLED:-true}" \
    > /dev/null 2>&1 < /dev/null &

echo "[ok] 服务已后台启动（setsid，脱离 ssh 会话）"

echo "===== [3/3] 启动验证 ====="
sleep 40
JPID=$(pgrep -x java | head -1 || true)
if [[ -z "$JPID" ]]; then echo "[错误] java 未启动，看日志: /root/logs/lucky-cloud/im-connect/error.log"; exit 1; fi
echo "[ok] java pid=$JPID"
echo "[ok] 监听端口: $(ss -tln | grep -oE ':190[0-9]{2}' | sort -u | tr '\n' ' ')"
curl -s -m 3 http://127.0.0.1:19000/health | head -c 120; echo
echo "[info] 心跳时间轮: $(grep '心跳时间轮已启动' /root/logs/lucky-cloud/im-connect/info.log | tail -1 | grep -oE 'tickMs=[0-9]+, timeoutTicks=[0-9]+')"
echo "[完成] 30w 服务端部署完成。压测机准备见 deploy-loader-30w.sh"
