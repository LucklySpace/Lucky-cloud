package com.xy.lucky.connect.loadtest;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.locks.LockSupport;

/**
 * im-connect 独立压测客户端（WebSocket / json 协议）。
 *
 * <p>目标：单压测机打满 10w 级长连接，实时观察连接数与吞吐，输出延迟分位数。
 * 与工程内 {@code WsLoadClient} 同协议（token 经 {@link JwtLite} 生成，与服务端 JwtUtil 兼容），
 * 增强点：
 * <ul>
 *   <li>实时监控线程：每秒输出 连接数/建连速率/在线/心跳/ACK 吞吐/滚动 10s 延迟分位/RSS；</li>
 *   <li>多端口轮转（{@code --ports N}）：配合服务端多端口监听，让单压测机突破
 *       单目标端口 6.4w 源端口上限（四元组 (src,srcPort,dst,dstPort) 中 dstPort 分化为 N 个）；</li>
 *   <li>双缓冲滚动延迟直方图（累计分位 + 最近窗口分位）；</li>
 *   <li>10w 级内存控制：无 pending map（消息模式关闭时）、每连接 handler 精简。</li>
 * </ul>
 *
 * <p>运行（压测机）：{@code java -Xms512m -Xmx2g -jar im-connect-loadtest.jar
 * --host 10.40.96.3 --base-port 19000 --ports 10 --connections 100000 --ramp-seconds 60
 * --hold-seconds 300 --heartbeat-ms 20000 --connect-concurrency 1024}
 */
public final class ConnectLoadTest {

    // ---------- 配置 ----------
    static final class Config {
        String host = "127.0.0.1";
        int basePort = 19000;
        int ports = 1;
        String path = "/im";
        int connections = 1_000;
        int rampSeconds = 30;
        int holdSeconds = 120;
        int heartbeatMs = 20_000;
        int ioThreads = Math.max(4, Math.min(16, Runtime.getRuntime().availableProcessors() * 2));
        int connectConcurrency = 512;
        int connectTimeoutMs = 10_000;
        int maxHandshakeWaitSec = 180;
        int reportIntervalSec = 1;
        String deviceType = "web";
        String userPrefix = "lt-";
        boolean sendRegister = true;
        boolean strict = false;
    }

    // ---------- 指标 ----------
    private final AtomicLong connectOk = new AtomicLong();
    private final AtomicLong connectFail = new AtomicLong();
    private final AtomicLong handshakeOk = new AtomicLong();
    private final AtomicLong handshakeFail = new AtomicLong();
    private final AtomicLong active = new AtomicLong();
    private final AtomicLong unexpectedClosed = new AtomicLong();
    private final AtomicLong hbSent = new AtomicLong();
    private final AtomicLong msgSent = new AtomicLong();
    private final AtomicLong ackRecv = new AtomicLong();
    private final AtomicBoolean teardown = new AtomicBoolean();
    private final Map<String, AtomicLong> connectFailReasons = new ConcurrentHashMap<>();

    /** 滚动窗口延迟直方图（双缓冲，report 线程每窗口交换）。 */
    private final RollingHistogram windowLatency = new RollingHistogram();
    /** 全周期累计延迟直方图。 */
    private final AtomicLongArray totalLatency = new AtomicLongArray(LAT_CAP_MS + 1);

    private static final int LAT_CAP_MS = 10_000;
    private static final long NANOS_PER_MS = 1_000_000L;

    // ---------- 入口 ----------
    public static void main(String[] args) throws Exception {
        Config c = parseArgs(args);
        System.out.println("im-connect 压测客户端启动: host=" + c.host + " basePort=" + c.basePort
                + " ports=" + c.ports + " connections=" + c.connections
                + " ramp=" + c.rampSeconds + "s hold=" + c.holdSeconds + "s heartbeat=" + c.heartbeatMs + "ms"
                + " ioThreads=" + c.ioThreads + " concurrency=" + c.connectConcurrency);
        System.out.println("JWT 自检: " + (JwtLite.verify(JwtLite.createAccessToken("smoke", 1L, 3600)) ? "OK" : "FAIL"));
        new ConnectLoadTest().run(c);
    }

    public void run(Config c) throws Exception {
        EventLoopGroup group = new NioEventLoopGroup(c.ioThreads);
        List<Channel> channels = Collections.synchronizedList(new ArrayList<>(Math.min(c.connections, 200_000)));
        long t0 = System.currentTimeMillis();

        Thread monitor = new Thread(() -> monitorLoop(c, t0), "loadtest-monitor");
        monitor.setDaemon(true);

        try {
            Bootstrap b = new Bootstrap()
                    .group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, c.connectTimeoutMs)
                    .option(ChannelOption.TCP_NODELAY, true)
                    .option(ChannelOption.SO_KEEPALIVE, true)
                    // 显式收窄 socket 缓冲：10w 连接 × 内核默认 rcvbuf/sndbuf(128KB+) 会吃掉十几 GB
                    // 虚拟内存并推高实际内存水位。长连接小包场景 16KB 收发缓冲绰绰有余。
                    // 内核侧通常取 max(SO_RCVBUF, tcp_rmem 中间值)，配合压测机 tcp_rmem/wmem 调小。
                    .option(ChannelOption.SO_RCVBUF, 16 * 1024)
                    .option(ChannelOption.SO_SNDBUF, 16 * 1024);

            long rampDelayNanosPerConn = c.rampSeconds <= 0 ? 0
                    : TimeUnit.SECONDS.toNanos(c.rampSeconds) / Math.max(1, c.connections);

            monitor.start();

            List<ChannelFuture> batch = new ArrayList<>(Math.max(1, c.connectConcurrency));
            for (int i = 0; i < c.connections; i++) {
                final String userId = c.userPrefix + i;
                // 24h 长稳场景 token 必须覆盖整个压测窗口：48h 有效期（服务端心跳会校验过期并踢连接）
                final String token = JwtLite.createAccessToken(userId, 1L, 3600 * 48);
                final int port = c.basePort + (c.ports > 1 ? (i % c.ports) : 0);
                URI uri = URI.create("ws://" + c.host + ":" + port + c.path
                        + "?token=" + token + "&deviceType=" + c.deviceType);
                WebSocketClientHandshaker handshaker = WebSocketClientHandshakerFactory.newHandshaker(
                        uri, WebSocketVersion.V13, "json", true, new DefaultHttpHeaders(), 1 << 20);

                final int userNo = i;
                ChannelFuture future = b.clone()
                        .handler(new ChannelInitializer<SocketChannel>() {
                            @Override
                            protected void initChannel(SocketChannel ch) {
                                ch.pipeline().addLast(new HttpClientCodec());
                                ch.pipeline().addLast(new HttpObjectAggregator(1 << 20));
                                ch.pipeline().addLast(new WsConnHandler(handshaker, c, userId, userNo, token));
                            }
                        })
                        .connect(c.host, port);
                batch.add(future);

                if (batch.size() >= Math.max(1, c.connectConcurrency)) {
                    awaitBatch(batch, channels, c);
                    batch.clear();
                }
                if (rampDelayNanosPerConn > 0) {
                    LockSupport.parkNanos(rampDelayNanosPerConn);
                }
            }
            awaitBatch(batch, channels, c);

            // 等待握手全部完成（或超时）
            awaitHandshakes(c.maxHandshakeWaitSec);
            long rampDoneMs = System.currentTimeMillis();
            System.out.printf("[建连完成] 目标=%,d TCP成功=%,d TCP失败=%,d 握手成功=%,d 握手失败=%,d 在线=%,d 耗时=%,dms%n",
                    c.connections, connectOk.get(), connectFail.get(), handshakeOk.get(), handshakeFail.get(),
                    active.get(), rampDoneMs - t0);

            // 稳态观察
            Thread.sleep(TimeUnit.SECONDS.toMillis(c.holdSeconds));
            long steadyOnline = active.get();
            System.out.printf("[稳态结束] 在线=%,d 心跳累计=%,d 意外断开=%,d%n", steadyOnline, hbSent.get(), unexpectedClosed.get());
        } finally {
            teardown.set(true);
            for (Channel ch : channels) {
                if (ch.isActive()) {
                    ch.close();
                }
            }
            group.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
        }
        report(c, System.currentTimeMillis() - t0);
        if (c.strict) {
            assertAcceptance(c);
        }
    }

    // ---------- 建连批次 ----------
    private void awaitBatch(List<ChannelFuture> batch, List<Channel> channels, Config c) {
        long waitMs = Math.max(1_000L, c.connectTimeoutMs + 1_000L);
        for (ChannelFuture future : batch) {
            if (!future.awaitUninterruptibly(waitMs)) {
                future.cancel(true);
                connectFail.incrementAndGet();
                recordFail("connect-timeout");
                continue;
            }
            if (future.isSuccess()) {
                channels.add(future.channel());
                connectOk.incrementAndGet();
            } else {
                connectFail.incrementAndGet();
                recordFail(failKey(future.cause()));
            }
        }
    }

    private void awaitHandshakes(int waitSeconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(Math.max(1, waitSeconds));
        while (System.nanoTime() < deadline) {
            if (handshakeOk.get() + handshakeFail.get() >= connectOk.get()) {
                return;
            }
            Thread.sleep(100L);
        }
    }

    // ---------- 实时监控 ----------
    private void monitorLoop(Config c, long t0) {
        long lastTs = System.nanoTime();
        long lastHb = hbSent.get();
        long lastAck = ackRecv.get();
        long lastConn = connectOk.get();
        long windowStart = t0;
        try {
            while (!teardown.get()) {
                Thread.sleep(c.reportIntervalSec * 1000L);
                long now = System.nanoTime();
                long nowMs = System.currentTimeMillis();
                double dtSec = (now - lastTs) / 1e9;
                long conn = connectOk.get();
                long wsOnline = handshakeOk.get();
                long hb = hbSent.get();
                long ack = ackRecv.get();
                long connectRate = dtSec > 0 ? (long) ((conn - lastConn) / dtSec) : 0;
                long hbRate = dtSec > 0 ? (long) ((hb - lastHb) / dtSec) : 0;
                long ackRate = dtSec > 0 ? (long) ((ack - lastAck) / dtSec) : 0;
                long[] win = windowLatency.snapshotAndReset();

                System.out.printf("[t+%5ds] conn=%,8d/%,d (%5.1f%%) ws-online=%,8d rate=%,6d/s hb=%,6d/s ack=%,6d/s"
                                + " lat10s(p50/p95/p99/max)=%d/%d/%d/%d ms rss=%s%n",
                        (nowMs - t0) / 1000L, conn, c.connections, conn * 100.0 / Math.max(1, c.connections),
                        wsOnline, connectRate, hbRate, ackRate,
                        percentile(win, 50), percentile(win, 95), percentile(win, 99), percentile(win, 100),
                        rss());
                lastTs = now;
                lastHb = hb;
                lastAck = ack;
                lastConn = conn;
                windowStart = nowMs;
            }
        } catch (InterruptedException ignored) {
        }
    }

    // ---------- 报告 ----------
    private void report(Config c, long totalMs) {
        long ack = ackRecv.get();
        System.out.println("======== im-connect 压测报告 ========");
        System.out.printf("目标连接      : %,d%n", c.connections);
        System.out.printf("建连成功/失败 : %,d / %,d%n", connectOk.get(), connectFail.get());
        if (!connectFailReasons.isEmpty()) {
            System.out.println("建连失败原因  :");
            connectFailReasons.entrySet().stream()
                    .sorted((l, r) -> Long.compare(r.getValue().get(), l.getValue().get()))
                    .forEach(e -> System.out.printf("  - %s = %,d%n", e.getKey(), e.getValue().get()));
        }
        System.out.printf("握手成功(在线): %,d (%.2f%%)%n", handshakeOk.get(),
                c.connections == 0 ? 0 : handshakeOk.get() * 100.0 / c.connections);
        System.out.printf("握手失败/意外断开: %,d / %,d%n", handshakeFail.get(), unexpectedClosed.get());
        System.out.printf("心跳发送      : %,d%n", hbSent.get());
        System.out.printf("消息发送/ACK  : %,d / %,d%n", msgSent.get(), ack);
        if (ack > 0) {
            System.out.printf("ACK 时延(ms)  : p50=%d p95=%d p99=%d max=%d%n",
                    percentile(totalLatency, 50), percentile(totalLatency, 95),
                    percentile(totalLatency, 99), percentile(totalLatency, 100));
            System.out.printf("ACK 吞吐      : ≈%,.0f msg/s%n", totalMs > 0 ? ack * 1000.0 / totalMs : ack);
        }
        System.out.printf("总耗时        : %,dms%n", totalMs);
        System.out.println("=============================");
    }

    private void assertAcceptance(Config c) {
        if (c.connections > 0) {
            double success = handshakeOk.get() / (double) c.connections;
            if (success < 0.995) {
                throw new AssertionError("握手成功率不达标: " + success);
            }
            double disconnectRate = handshakeOk.get() == 0 ? 0 : unexpectedClosed.get() / (double) handshakeOk.get();
            if (disconnectRate > 0.001) {
                throw new AssertionError("意外断开率不达标: " + disconnectRate);
            }
        }
    }

    // ---------- 工具 ----------
    private void recordFail(String reason) {
        connectFailReasons.computeIfAbsent(reason, ignored -> new AtomicLong()).incrementAndGet();
    }

    private String failKey(Throwable cause) {
        if (cause == null) {
            return "unknown";
        }
        String msg = cause.getMessage();
        return (msg == null || msg.isBlank()) ? cause.getClass().getSimpleName()
                : cause.getClass().getSimpleName() + ": " + msg;
    }

    private void recordLatency(long ms) {
        int bucket = (int) Math.min(Math.max(ms, 0), LAT_CAP_MS);
        totalLatency.incrementAndGet(bucket);
        windowLatency.record(bucket);
    }

    static long percentile(long[] hist, int p) {
        long total = 0;
        for (long v : hist) {
            total += v;
        }
        if (total == 0) {
            return 0;
        }
        long target = (long) Math.ceil(total * (p / 100.0));
        long cum = 0;
        for (int i = 0; i < hist.length; i++) {
            cum += hist[i];
            if (cum >= target) {
                return i; // 桶索引即毫秒值
            }
        }
        return hist.length - 1;
    }

    static long percentile(AtomicLongArray hist, int p) {
        long total = 0;
        for (int i = 0; i <= LAT_CAP_MS; i++) {
            total += hist.get(i);
        }
        if (total == 0) {
            return 0;
        }
        long target = (long) Math.ceil(total * (p / 100.0));
        long cum = 0;
        for (int i = 0; i <= LAT_CAP_MS; i++) {
            cum += hist.get(i);
            if (cum >= target) {
                return i;
            }
        }
        return LAT_CAP_MS;
    }

    static String rss() {
        try {
            for (String line : Files.readAllLines(Path.of("/proc/self/status"))) {
                if (line.startsWith("VmRSS:")) {
                    return (Long.parseLong(line.replaceAll("[^0-9]", "")) / 1024) + "MB";
                }
            }
        } catch (Exception ignored) {
        }
        return "?";
    }

    /** 双缓冲滚动直方图：report 线程轮换读侧，record 线程写活动侧。 */
    static final class RollingHistogram {
        private final AtomicLongArray[] buffers = {new AtomicLongArray(LAT_CAP_MS + 1), new AtomicLongArray(LAT_CAP_MS + 1)};
        private volatile int active = 0;

        void record(int bucket) {
            buffers[active].incrementAndGet(bucket);
        }

        long[] snapshotAndReset() {
            int reading = active;
            active = 1 - reading;          // 先切写侧，读侧随后归零（record 线程只会写新 active）
            AtomicLongArray old = buffers[reading];
            long[] copy = new long[LAT_CAP_MS + 1];
            for (int i = 0; i <= LAT_CAP_MS; i++) {
                copy[i] = old.getAndSet(i, 0);
            }
            return copy;
        }
    }

    // ---------- 单连接处理器 ----------
    private final class WsConnHandler extends SimpleChannelInboundHandler<Object> {
        private final WebSocketClientHandshaker handshaker;
        private final Config cfg;
        private final String userId;
        private final String token;
        private boolean established;
        private boolean tcpActive;

        WsConnHandler(WebSocketClientHandshaker handshaker, Config cfg, String userId, int userNo, String token) {
            this.handshaker = handshaker;
            this.cfg = cfg;
            this.userId = userId;
            this.token = token;
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            tcpActive = true;
            handshaker.handshake(ctx.channel());
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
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
        protected void channelRead0(ChannelHandlerContext ctx, Object msg) {
            Channel ch = ctx.channel();
            if (!handshaker.isHandshakeComplete()) {
                if (msg instanceof FullHttpResponse resp) {
                    handshaker.finishHandshake(ch, resp);
                    established = true;
                    handshakeOk.incrementAndGet();
                    active.incrementAndGet();
                    if (cfg.sendRegister) {
                        sendRegister(ch);
                    }
                    scheduleHeartbeat(ch);
                }
                return;
            }
            if (msg instanceof TextWebSocketFrame text) {
                onServerText(text.text());
            }
        }

        private void sendRegister(Channel ch) {
            String payload = "{\"code\":200,\"requestId\":\"login-" + userId + "\","
                    + "\"token\":\"" + token + "\",\"deviceType\":\"" + cfg.deviceType + "\"}";
            ch.writeAndFlush(new TextWebSocketFrame(payload), ch.voidPromise());
        }

        private void scheduleHeartbeat(Channel ch) {
            if (cfg.heartbeatMs <= 0) {
                return;
            }
            long jitter = Math.max(1L, cfg.heartbeatMs / 10L);
            long initialDelay = ThreadLocalRandom.current().nextLong(
                    Math.max(1L, cfg.heartbeatMs - jitter), cfg.heartbeatMs + jitter + 1L);
            ch.eventLoop().scheduleAtFixedRate(() -> {
                if (!ch.isActive()) {
                    return;
                }
                String payload = "{\"code\":206,\"requestId\":\"hb-" + userId + "-" + System.nanoTime()
                        + "\",\"timestamp\":" + System.currentTimeMillis() + "}";
                ch.writeAndFlush(new TextWebSocketFrame(payload), ch.voidPromise());
                hbSent.incrementAndGet();
            }, initialDelay, cfg.heartbeatMs, TimeUnit.MILLISECONDS);
        }

        private void onServerText(String json) {
            // 只关心 301 ACK_RESP / 304 SEND_FAILED（消息模式回执；纯连接容量压测无消息则不解析）
            if (json == null || !json.contains("\"301\"") && !json.contains("\"code\":301")
                    && !json.contains("\"304\"") && !json.contains("\"code\":304")) {
                return;
            }
            try {
                // 轻量解析：仅提取 code 与 requestId
                String code = extract(json, "\"code\":");
                String reqId = extract(json, "\"requestId\":");
                if (code == null || reqId == null) {
                    return;
                }
                if ("301".equals(code) || "304".equals(code)) {
                    ackRecv.incrementAndGet();
                }
            } catch (Exception ignored) {
            }
        }

        private String extract(String json, String key) {
            int idx = json.indexOf(key);
            if (idx < 0) {
                return null;
            }
            int start = idx + key.length();
            int end = start;
            while (end < json.length() && json.charAt(end) != ',' && json.charAt(end) != '}') {
                end++;
            }
            return json.substring(start, end).replace("\"", "").trim();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }

    // ---------- 参数解析 ----------
    static Config parseArgs(String[] args) {
        Config c = new Config();
        Map<String, String> kv = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.startsWith("--")) {
                String[] pair = arg.substring(2).split("=", 2);
                String key = pair[0];
                if (pair.length > 1) {
                    kv.put(key, pair[1]);
                } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                    kv.put(key, args[++i]);   // 兼容 "--key value" 空格分隔
                } else {
                    kv.put(key, "true");      // 布尔开关
                }
            }
        }
        c.host = kv.getOrDefault("host", c.host);
        c.basePort = intOf(kv, "base-port", c.basePort);
        c.ports = intOf(kv, "ports", c.ports);
        c.path = kv.getOrDefault("path", c.path);
        c.connections = intOf(kv, "connections", c.connections);
        c.rampSeconds = intOf(kv, "ramp-seconds", c.rampSeconds);
        c.holdSeconds = intOf(kv, "hold-seconds", c.holdSeconds);
        c.heartbeatMs = intOf(kv, "heartbeat-ms", c.heartbeatMs);
        c.ioThreads = intOf(kv, "io-threads", c.ioThreads);
        c.connectConcurrency = intOf(kv, "connect-concurrency", c.connectConcurrency);
        c.connectTimeoutMs = intOf(kv, "connect-timeout-ms", c.connectTimeoutMs);
        c.maxHandshakeWaitSec = intOf(kv, "max-handshake-wait-sec", c.maxHandshakeWaitSec);
        c.reportIntervalSec = intOf(kv, "report-interval-sec", c.reportIntervalSec);
        c.deviceType = kv.getOrDefault("device-type", c.deviceType);
        c.userPrefix = kv.getOrDefault("user-prefix", c.userPrefix);
        c.sendRegister = boolOf(kv, "send-register", c.sendRegister);
        c.strict = boolOf(kv, "strict", c.strict);
        return c;
    }

    private static int intOf(Map<String, String> kv, String key, int def) {
        String v = kv.get(key);
        return v == null ? def : Integer.parseInt(v);
    }

    private static boolean boolOf(Map<String, String> kv, String key, boolean def) {
        String v = kv.get(key);
        return v == null ? def : Boolean.parseBoolean(v);
    }
}
