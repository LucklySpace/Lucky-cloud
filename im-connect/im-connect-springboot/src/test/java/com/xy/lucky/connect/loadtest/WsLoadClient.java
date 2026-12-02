package com.xy.lucky.connect.loadtest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.core.utils.JwtUtil;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;

import java.net.URI;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 可复用的 WebSocket 压测客户端（im-connect 接入层）。
 * <p>
 * 用真实 Netty WS 客户端对 connect 节点做负载：JWT 鉴权 → 爬坡建连 → 稳态发消息 → 采集 ACK 时延。
 * 用途：
 * <ol>
 *   <li>测<b>最大在线</b>：设 {@code msgIntervalMs=0} 只建连保活，把 {@code connections} 逐步调大，
 *       观察 connectOk / 内存 / 直到出现失败，即单节点在线上限；</li>
 *   <li>测<b>消息吞吐/时延</b>：设 {@code msgIntervalMs>0}，看 ACK p50/p95/p99 与吞吐。</li>
 * </ol>
 * 前置：目标 connect 节点以 <b>json</b> 协议运行（{@code lucky.im.connect.netty.protocol=json}），
 * JVM/OS 已放开 fd 上限（{@code ulimit -n}）。token 用项目 {@link JwtUtil} 生成，保证与服务端一致。
 * <p>
 * 通过 {@link WsLoadTest} 以系统属性驱动运行（默认不在 CI 执行）。
 */
public final class WsLoadClient {

    public static final class Config {
        public String host = "127.0.0.1";
        public int port = 19000;
        public int ports = 1;              // 服务端连续端口数;连接在 [port, port+ports) 间轮转，缓解单端口临时端口约束
        public String path = "/im";
        public String protocol = "json";
        public String deviceType = "web";
        public String userPrefix = "lt-";
        public long userBase = 0;          // >0 时使用数字用户池: userBase + (i % userPoolSize)
        public int userPoolSize = 0;
        public int connections = 1_000;
        public int rampSeconds = 10;
        public int holdSeconds = 30;
        public int heartbeatIntervalMs = 20_000;
        public boolean sendRegister = true;
        public int msgIntervalMs = 0;      // 0 = 只保活测最大在线
        public int ioThreads = Math.max(4, Runtime.getRuntime().availableProcessors());
        public int connectConcurrency = 512;
        public int connectTimeoutMs = 10_000;
        public int handshakeWaitSeconds = 30;
        public boolean strict = true;
        public double minHandshakeSuccessRate = 0.995;
        public double maxUnexpectedDisconnectRate = 0.001;
    }

    // ---- 指标 ----
    private final AtomicLong connectOk = new AtomicLong();
    private final AtomicLong connectFail = new AtomicLong();
    private final AtomicLong handshakeOk = new AtomicLong();
    private final AtomicLong handshakeFail = new AtomicLong();
    private final AtomicLong msgSent = new AtomicLong();
    private final AtomicLong ackRecv = new AtomicLong();
    /** 下行投递计数：收件人真正收到的消息帧（非 301/304 上行回执），用于端到端上下行链路验证。 */
    private final AtomicLong downlinkRecv = new AtomicLong();
    private final java.util.Map<Integer, AtomicLong> downlinkCodes = new java.util.concurrent.ConcurrentHashMap<>();
    private final AtomicLong active = new AtomicLong();
    private final AtomicLong unexpectedClosed = new AtomicLong();
    private final AtomicBoolean teardown = new AtomicBoolean();
    private final ConcurrentHashMap<String, AtomicLong> connectFailReasons = new ConcurrentHashMap<>();

    // 时延直方图（毫秒桶，0..CAP，末桶为溢出）
    private static final int LAT_CAP_MS = 10_000;
    private final AtomicLongArray latencyMs = new AtomicLongArray(LAT_CAP_MS + 1);

    private static final ObjectMapper JSON = new ObjectMapper();

    public void run(Config c) throws Exception {
        if ("proto".equalsIgnoreCase(c.protocol) && c.msgIntervalMs > 0) {
            throw new IllegalArgumentException("proto 当前支持建连/注册/心跳容量场景；消息吞吐场景请使用 json");
        }
        EventLoopGroup group = new NioEventLoopGroup(c.ioThreads);
        List<Channel> channels = Collections.synchronizedList(new ArrayList<>(c.connections));
        long t0 = System.currentTimeMillis();
        long steadyOnline = 0L;
        try {
            Bootstrap b = new Bootstrap()
                    .group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, c.connectTimeoutMs)
                    .option(ChannelOption.TCP_NODELAY, true);

            long rampDelayNanosPerConn = c.rampSeconds <= 0 ? 0
                    : TimeUnit.SECONDS.toNanos(c.rampSeconds) / Math.max(1, c.connections);

            List<ChannelFuture> connectBatch = new ArrayList<>(Math.max(1, c.connectConcurrency));
            for (int i = 0; i < c.connections; i++) {
                final String userId = userId(c, i);
                final String token = JwtUtil.createToken(userId, 1L, 2, ChronoUnit.HOURS);
                final int port = c.port + (c.ports > 1 ? (i % c.ports) : 0);
                URI uri = URI.create("ws://" + c.host + ":" + port + c.path
                        + "?token=" + token + "&deviceType=" + c.deviceType);

                WebSocketClientHandshaker handshaker = WebSocketClientHandshakerFactory.newHandshaker(
                        uri, WebSocketVersion.V13, c.protocol, true, new DefaultHttpHeaders(), 1 << 20);

                final int userNo = i;
                ChannelFuture future = b.clone()
                        .handler(new ChannelInitializer<SocketChannel>() {
                            @Override
                            protected void initChannel(SocketChannel ch) {
                                ch.pipeline().addLast(new HttpClientCodec());
                                ch.pipeline().addLast(new HttpObjectAggregator(1 << 20));
                                ch.pipeline().addLast(new WsConnectionHandler(handshaker, c, userId, userNo, token));
                            }
                        })
                        .connect(c.host, port);
                connectBatch.add(future);

                if (connectBatch.size() >= Math.max(1, c.connectConcurrency)) {
                    awaitConnectBatch(connectBatch, channels, c.connectTimeoutMs);
                    connectBatch.clear();
                }

                if (rampDelayNanosPerConn > 0) {
                    java.util.concurrent.locks.LockSupport.parkNanos(rampDelayNanosPerConn);
                }
            }
            awaitConnectBatch(connectBatch, channels, c.connectTimeoutMs);

            awaitHandshakes(c.handshakeWaitSeconds);
            long rampDoneMs = System.currentTimeMillis();
            System.out.printf("[WS压测] 建连完成: 目标=%,d TCP成功=%,d TCP失败=%,d 握手成功=%,d 握手失败=%,d 建连耗时=%,dms%n",
                    c.connections, connectOk.get(), connectFail.get(), handshakeOk.get(), handshakeFail.get(), rampDoneMs - t0);

            // 稳态保活/发送
            Thread.sleep(TimeUnit.SECONDS.toMillis(c.holdSeconds));
            steadyOnline = active.get();
        } finally {
            teardown.set(true);
            for (Channel ch : channels) {
                if (ch.isActive()) {
                    ch.close();
                }
            }
            group.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
        }
        report(c, System.currentTimeMillis() - t0, steadyOnline);
        assertAcceptance(c);
    }

    private void awaitConnectBatch(List<ChannelFuture> batch, List<Channel> channels, int connectTimeoutMs) {
        long waitMs = Math.max(1_000L, connectTimeoutMs + 1_000L);
        for (ChannelFuture future : batch) {
            if (!future.awaitUninterruptibly(waitMs)) {
                future.cancel(true);
                connectFail.incrementAndGet();
                recordConnectFailure("connect-timeout");
                continue;
            }
            if (future.isSuccess()) {
                channels.add(future.channel());
                connectOk.incrementAndGet();
            } else {
                connectFail.incrementAndGet();
                recordConnectFailure(failureKey(future.cause()));
            }
        }
    }

    private void recordConnectFailure(String reason) {
        connectFailReasons.computeIfAbsent(reason, ignored -> new AtomicLong()).incrementAndGet();
    }

    private String failureKey(Throwable cause) {
        if (cause == null) {
            return "unknown";
        }
        String message = cause.getMessage();
        if (message == null || message.isBlank()) {
            return cause.getClass().getSimpleName();
        }
        return cause.getClass().getSimpleName() + ": " + message;
    }

    private void awaitHandshakes(int waitSeconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(Math.max(1, waitSeconds));
        while (System.nanoTime() < deadline) {
            if (handshakeOk.get() + handshakeFail.get() >= connectOk.get()) {
                return;
            }
            Thread.sleep(20L);
        }
    }

    private void report(Config c, long totalMs, long steadyOnline) {
        long ack = ackRecv.get();
        System.out.println("======== WS 压测报告 ========");
        System.out.printf("目标连接      : %,d%n", c.connections);
        System.out.printf("建连成功/失败 : %,d / %,d%n", connectOk.get(), connectFail.get());
        if (!connectFailReasons.isEmpty()) {
            System.out.println("建连失败原因  :");
            connectFailReasons.entrySet().stream()
                    .sorted((left, right) -> Long.compare(right.getValue().get(), left.getValue().get()))
                    .forEach(entry -> System.out.printf("  - %s = %,d%n", entry.getKey(), entry.getValue().get()));
        }
        System.out.printf("握手成功(在线): %,d%n", handshakeOk.get());
        System.out.printf("稳态在线      : %,d%n", steadyOnline);
        System.out.printf("握手失败/意外断开 : %,d / %,d%n", handshakeFail.get(), unexpectedClosed.get());
        System.out.printf("消息发送/ACK  : %,d / %,d%n", msgSent.get(), ack);
        if (ack > 0) {
            System.out.printf("ACK 时延(ms)  : p50=%d p95=%d p99=%d max=%d%n",
                    percentile(50), percentile(95), percentile(99), percentile(100));
            double tput = totalMs > 0 ? ack * 1000.0 / totalMs : ack;
            System.out.printf("ACK 吞吐      : ≈%,.0f msg/s%n", tput);
        }
        long downlink = downlinkRecv.get();
        System.out.printf("下行投递(到达): %,d%n", downlink);
        if (downlink > 0) {
            double dTput = totalMs > 0 ? downlink * 1000.0 / totalMs : downlink;
            System.out.printf("下行吞吐      : ≈%,.0f msg/s%n", dTput);
            System.out.printf("端到端投达率  : %.2f%% (下行到达/上行发送)%n",
                    msgSent.get() == 0 ? 0.0 : downlink * 100.0 / msgSent.get());
            System.out.printf("下行帧 code 分布: %s%n", downlinkCodes.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue().get())
                    .collect(java.util.stream.Collectors.joining(", ")));
        }
        System.out.printf("总耗时        : %,dms%n", totalMs);
        System.out.println("=============================");
    }

    private void assertAcceptance(Config c) {
        if (!c.strict) {
            return;
        }
        double successRate = c.connections == 0 ? 1.0 : handshakeOk.get() / (double) c.connections;
        if (successRate < c.minHandshakeSuccessRate) {
            throw new AssertionError("握手成功率不达标: actual=" + successRate
                    + ", required=" + c.minHandshakeSuccessRate);
        }
        double disconnectRate = handshakeOk.get() == 0 ? 0.0 : unexpectedClosed.get() / (double) handshakeOk.get();
        if (disconnectRate > c.maxUnexpectedDisconnectRate) {
            throw new AssertionError("稳态意外断开率不达标: actual=" + disconnectRate
                    + ", allowed=" + c.maxUnexpectedDisconnectRate);
        }
    }

    private long percentile(int p) {
        long total = 0;
        for (int i = 0; i <= LAT_CAP_MS; i++) total += latencyMs.get(i);
        if (total == 0) return 0;
        long target = (long) Math.ceil(total * (p / 100.0));
        long cum = 0;
        for (int i = 0; i <= LAT_CAP_MS; i++) {
            cum += latencyMs.get(i);
            if (cum >= target) return i;
        }
        return LAT_CAP_MS;
    }

    private void recordLatency(long ms) {
        int bucket = (int) Math.min(Math.max(ms, 0), LAT_CAP_MS);
        latencyMs.incrementAndGet(bucket);
    }

    /**
     * 单连接处理器：完成 WS 握手 → 按需周期发送 → 收 ACK 记录时延。
     */
    private final class WsConnectionHandler extends io.netty.channel.SimpleChannelInboundHandler<Object> {
        private final WebSocketClientHandshaker handshaker;
        private final Config cfg;
        private final String userId;
        private final int userNo;
        private final String token;
        private final java.util.concurrent.ConcurrentHashMap<String, Long> pending = new java.util.concurrent.ConcurrentHashMap<>();
        private io.netty.channel.ChannelPromise handshakeFuture;

        private boolean established;
        private boolean tcpActive;

        WsConnectionHandler(WebSocketClientHandshaker handshaker, Config cfg, String userId, int userNo, String token) {
            this.handshaker = handshaker;
            this.cfg = cfg;
            this.userId = userId;
            this.userNo = userNo;
            this.token = token;
        }

        @Override
        public void handlerAdded(io.netty.channel.ChannelHandlerContext ctx) {
            handshakeFuture = ctx.newPromise();
        }

        @Override
        public void channelActive(io.netty.channel.ChannelHandlerContext ctx) {
            tcpActive = true;
            handshaker.handshake(ctx.channel());
        }

        @Override
        public void channelInactive(io.netty.channel.ChannelHandlerContext ctx) {
            if (established) {
                active.decrementAndGet();
                if (!teardown.get()) {
                    unexpectedClosed.incrementAndGet();
                }
            } else if (tcpActive) {
                handshakeFail.incrementAndGet();
            }
        }

        @Override
        protected void channelRead0(io.netty.channel.ChannelHandlerContext ctx, Object msg) throws Exception {
            Channel ch = ctx.channel();
            if (!handshaker.isHandshakeComplete()) {
                if (msg instanceof io.netty.handler.codec.http.FullHttpResponse resp) {
                    handshaker.finishHandshake(ch, resp);
                    handshakeFuture.setSuccess();
                    established = true;
                    handshakeOk.incrementAndGet();
                    active.incrementAndGet();
                    if (cfg.sendRegister) {
                        sendRegister(ch);
                    }
                    scheduleHeartbeat(ch);
                    scheduleSends(ch);
                }
                return;
            }
            if (msg instanceof io.netty.handler.codec.http.websocketx.TextWebSocketFrame text) {
                onServerMessage(text.text());
            } else if (msg instanceof io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame binary) {
                onServerMessage(IMessageProto.IMessageWrap.parseFrom(binary.content().nioBuffer()));
            }
        }

        private void sendRegister(Channel ch) {
            String requestId = "login-" + userId;
            if ("proto".equalsIgnoreCase(cfg.protocol)) {
                IMessageProto.IMessageWrap message = IMessageProto.IMessageWrap.newBuilder()
                        .setCode(200)
                        .setRequestId(requestId)
                        .setToken(token)
                        .setDeviceType(cfg.deviceType)
                        .build();
                ch.writeAndFlush(new io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame(
                        io.netty.buffer.Unpooled.wrappedBuffer(message.toByteArray())));
                return;
            }
            String payload = "{\"code\":200,\"requestId\":\"" + requestId + "\","
                    + "\"token\":\"" + token + "\",\"deviceType\":\"" + cfg.deviceType + "\"}";
            ch.writeAndFlush(new io.netty.handler.codec.http.websocketx.TextWebSocketFrame(payload));
        }

        private void scheduleHeartbeat(Channel ch) {
            if (cfg.heartbeatIntervalMs <= 0) {
                return;
            }
            long jitter = Math.max(1L, cfg.heartbeatIntervalMs / 10L);
            long initialDelay = java.util.concurrent.ThreadLocalRandom.current().nextLong(
                    Math.max(1L, cfg.heartbeatIntervalMs - jitter), cfg.heartbeatIntervalMs + jitter + 1L);
            ch.eventLoop().scheduleAtFixedRate(() -> {
                if (!ch.isActive()) return;
                String requestId = "hb-" + userId + "-" + System.nanoTime();
                if ("proto".equalsIgnoreCase(cfg.protocol)) {
                    IMessageProto.IMessageWrap heartbeat = IMessageProto.IMessageWrap.newBuilder()
                            .setCode(206)
                            .setRequestId(requestId)
                            .setTimestamp(System.currentTimeMillis())
                            .build();
                    ch.writeAndFlush(new io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame(
                            io.netty.buffer.Unpooled.wrappedBuffer(heartbeat.toByteArray())), ch.voidPromise());
                } else {
                    String payload = "{\"code\":206,\"requestId\":\"" + requestId
                            + "\",\"timestamp\":" + System.currentTimeMillis() + "}";
                    ch.writeAndFlush(new io.netty.handler.codec.http.websocketx.TextWebSocketFrame(payload), ch.voidPromise());
                }
            }, initialDelay, cfg.heartbeatIntervalMs, TimeUnit.MILLISECONDS);
        }

        private void scheduleSends(Channel ch) {
            if (cfg.msgIntervalMs <= 0) {
                return;
            }
            ch.eventLoop().scheduleAtFixedRate(() -> {
                if (!ch.isActive()) return;
                String reqId = userId + "-" + System.nanoTime();
                String toId = userId(cfg, userNo + 1);
                long now = System.currentTimeMillis();
                String payload = "{\"code\":1000,\"requestId\":\"" + reqId + "\","
                        + "\"deviceType\":\"" + cfg.deviceType + "\","
                        + "\"data\":{"
                        + "\"toId\":\"" + toId + "\","
                        + "\"messageType\":1000,"
                        + "\"messageTempId\":\"" + reqId + "\","
                        + "\"messageContentType\":1,"
                        + "\"messageTime\":" + now + ","
                        + "\"messageBody\":{\"text\":\"lt\"}"
                        + "},"
                        + "\"ids\":[\"" + userId + "\",\"" + toId + "\"]}";
                pending.put(reqId, System.nanoTime());
                ch.writeAndFlush(new io.netty.handler.codec.http.websocketx.TextWebSocketFrame(payload));
                msgSent.incrementAndGet();
            }, cfg.msgIntervalMs, cfg.msgIntervalMs, TimeUnit.MILLISECONDS);
        }

        private void onServerMessage(String json) {
            try {
                JsonNode node = JSON.readTree(json);
                JsonNode codeNode = node.get("code");
                JsonNode reqNode = node.get("requestId");
                if (codeNode == null || reqNode == null) return;
                int code = codeNode.asInt();
                // 301 ACK_RESP（服务端确认已可靠接收）/ 304 SEND_FAILED
                if (code == 301 || code == 304) {
                    Long sent = pending.remove(reqNode.asText());
                    if (sent != null) {
                        ackRecv.incrementAndGet();
                        recordLatency(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - sent));
                    }
                } else {
                    // 非上行回执 = 收件人收到的下行消息帧（端到端投递到达）
                    downlinkRecv.incrementAndGet();
                    downlinkCodes.computeIfAbsent(code, ignored -> new AtomicLong()).incrementAndGet();
                }
            } catch (Exception ignore) {
                // 非 JSON / 解析失败忽略
            }
        }

        private void onServerMessage(IMessageProto.IMessageWrap message) {
            int code = message.getCode();
            if (code != 301 && code != 304) {
                return;
            }
            Long sent = pending.remove(message.getRequestId());
            if (sent != null) {
                ackRecv.incrementAndGet();
                recordLatency(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - sent));
            }
        }

        @Override
        public void exceptionCaught(io.netty.channel.ChannelHandlerContext ctx, Throwable cause) {
            if (handshakeFuture != null && !handshakeFuture.isDone()) {
                handshakeFuture.setFailure(cause);
            }
            ctx.close();
        }
    }

    private static String userId(Config c, int i) {
        if (c.userBase > 0 && c.userPoolSize > 0) {
            return String.valueOf(c.userBase + Math.floorMod(i, c.userPoolSize));
        }
        return c.userPrefix + i;
    }
}
