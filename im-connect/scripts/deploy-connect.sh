#!/usr/bin/env bash
# ============================================================
# 服务端部署：用 overlay compose 把 im-connect 切成压测配置并重建容器
# 适用：B 机 66.42.60.74（内网 10.40.96.3）
# 变更（相对线上原配置）：
#   1. 多端口监听 19000-19009（10 端口，分摊 accept 压力 + 供压测机源端口分化）
#   2. 协议 proto -> json（压测客户端走 json；压测结束可切回）
#   3. JAVA_OPTS 加大：Xmx3g / MaxDirectMemorySize=1g（10w 连接内存预算）
#   4. ulimit nofile=262144（10w fd + 依赖客户端 + 日志余量）
# 用法：
#   bash deploy-connect.sh            # 应用压测配置并重建容器
#   bash deploy-connect.sh --restore  # 移除 overlay，恢复线上配置
# 前置：已在 B 机执行过 server-tune.sh；本脚本需在 compose 目录下执行或指定
#   COMPOSE_DIR=/path bash deploy-connect.sh
# ============================================================
set -euo pipefail

COMPOSE_DIR="${COMPOSE_DIR:-/opt/lucky-cloud/apps}"
BASE_COMPOSE="${COMPOSE_DIR}/docker-compose.apps.yml"
OVERLAY="${COMPOSE_DIR}/im-connect-loadtest.override.yml"
SERVICE=im-connect          # compose service 名
CONTAINER=lucky-im-connect  # 容器名

if [[ ! -f "$BASE_COMPOSE" ]]; then
  echo "[错误] 未找到 $BASE_COMPOSE，请设置 COMPOSE_DIR" >&2
  exit 1
fi

if [[ "${1:-}" == "--restore" ]]; then
  if [[ -f "$OVERLAY" ]]; then
    rm -f "$OVERLAY"
    echo "[restore] 已删除 overlay：$OVERLAY"
  fi
  docker compose -p lucky-cloud-apps -f "$BASE_COMPOSE" up -d --no-deps "$SERVICE"
  echo "[restore] im-connect 已按原配置重建"
  exit 0
fi

cat > "$OVERLAY" <<'EOF'
# 压测专用 overlay：仅覆盖 im-connect 服务（docker compose merge 语义）
services:
  im-connect:
    environment:
      # ---- 依赖全部改走 VPC 内网（10.40.96.4），压测流量不碰公网 ----
      # 10w 连接的心跳路由续期(≈5k/s EXPIRE)、注册写 Redis、上行 Kafka，若走公网
      # 会产生持续高强度公网流量，触发 Vultr 滥用风控甚至封号；VPC 内网完全隔离。
      NACOS_SERVER_ADDR: 10.40.96.4:8848
      NACOS_ADDR: 10.40.96.4:8848
      NACOS_CONSOLE_ADDR: 10.40.96.4:8080
      DEV_SERVER_HOST: 10.40.96.4
      DB_HOST: 10.40.96.4
      IM_LEAF_DB_URL: jdbc:postgresql://10.40.96.4:5432/im-core
      IM_OSS_DB_URL: jdbc:postgresql://10.40.96.4:5432/im-core
      IM_SYSTEM_DB_URL: jdbc:postgresql://10.40.96.4:5432/im-system
      IM_CORE_DB_URL: jdbc:postgresql://10.40.96.4:5432/im-core
      IM_PUSH_DATASOURCE_URL: jdbc:postgresql://10.40.96.4:5432/im-core
      REDIS_HOST: 10.40.96.4
      KAFKA_BOOTSTRAP_SERVERS: 10.40.96.4:9092
      RABBITMQ_HOST: 10.40.96.4
      LIVEKIT_SERVER_URL: ws://10.40.96.4:7880
      IM_OSS_ENDPOINT: http://10.40.96.4:9000
      IM_OSS_PUBLIC_ENDPOINT: http://10.40.96.4:9000
      IM_SYSTEM_UPLOAD_PUBLIC_BASE_URL: http://10.40.96.4:9000
      IM_OSS_NSFW_ENDPOINT: http://10.40.96.4:3333/classify
      SENTINEL_DASHBOARD: 10.40.96.4:8858
      # ---- 压测配置 ----
      LUCKY_IM_CONNECT_NETTY_PROTOCOL: json
      LUCKY_IM_CONNECT_NETTY_WEBSOCKET_MAX_FRAME_PAYLOAD_LENGTH: 655360
      JAVA_OPTS: >-
        -Xms512m -Xmx3g
        -XX:MaxDirectMemorySize=1g
        -XX:+UseG1GC -XX:MaxGCPauseMillis=100
        -XX:+ParallelRefProcEnabled
        -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/log/lucky-cloud/im-connect
    ulimits:
      nofile:
        soft: 262144
        hard: 262144
    command:
      - sh
      - -lc
      - >-
        exec java $${JAVA_OPTS:-} -jar /app/app.jar
        --lucky.im.connect.netty.websocket.port[0]=19000
        --lucky.im.connect.netty.websocket.port[1]=19001
        --lucky.im.connect.netty.websocket.port[2]=19002
        --lucky.im.connect.netty.websocket.port[3]=19003
        --lucky.im.connect.netty.websocket.port[4]=19004
        --lucky.im.connect.netty.websocket.port[5]=19005
        --lucky.im.connect.netty.websocket.port[6]=19006
        --lucky.im.connect.netty.websocket.port[7]=19007
        --lucky.im.connect.netty.websocket.port[8]=19008
        --lucky.im.connect.netty.websocket.port[9]=19009
EOF

echo "[1/3] 已生成 overlay: $OVERLAY"
docker compose -p lucky-cloud-apps -f "$BASE_COMPOSE" -f "$OVERLAY" up -d --no-deps "$SERVICE"
echo "[2/3] 容器已重建（host 网络，无需端口映射）"

sleep 6
echo "[3/3] 验证监听端口："
ss -tlnp 2>/dev/null | grep -E ":1900[0-9]" || docker exec "$CONTAINER" sh -c 'ss -tlnp 2>/dev/null || netstat -tlnp 2>/dev/null' | grep -E ":1900[0-9]" || echo "  （未看到 1900x 监听，请查容器日志 docker logs $CONTAINER --tail 50）"
