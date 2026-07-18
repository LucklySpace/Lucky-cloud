package com.xy.lucky.connect.loadtest;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.WebSocketPostHandshakeHandler;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.connect.netty.service.ChannelCleanupHelper;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.core.enums.IMDeviceType;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import io.netty.util.internal.PlatformDependent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.Mockito.mock;

/**
 * 实测 Netty 接入层单机<b>最大同时在线</b>（自包含，进程内起真实 Netty WS 服务 + 客户端）。
 * <p>
 * 服务端复刻 {@code WebSocketTemplate} 的关键配置：childOption(WRITE_BUFFER_WATER_MARK/SO_RCVBUF/
 * ALLOCATOR/TCP_NODELAY) + 管线(HttpServerCodec→HttpObjectAggregator→WebSocketServerProtocolHandler)，
 * 握手完成后注册进<b>真实 {@link UserChannelMap}</b>和复用式 {@link HeartbeatTimeoutWheel}，
 * 从而反映连接注册表与心跳状态的真实常驻内存。
 * 略去 JWT/MQ（只影响每消息 CPU，不影响空闲最大在线）。
 * <p>
 * 为绕开本机临时端口上限(~16k)，服务端监听多个端口，客户端跨端口分摊连接。
 * 结果是<b>本机 loopback 实测值</b>（受 fd/临时端口/内存约束），并据每连接内存外推到生产。
 * <p>默认不跑；开启：{@code -Dmaxonline.enabled=true}，可调 {@code -Dmo.target/-Dmo.ports/-Dmo.workers}。
 */
class NettyMaxOnlineTest {

    private final AtomicInteger online = new AtomicInteger();
    private final AtomicInteger serverHandshakes = new AtomicInteger();

    @Test
    @EnabledIfSystemProperty(named = "maxonline.enabled", matches = "true")
    void measure() throws Exception {
        // 压制每连接 INFO 日志噪声与开销（注册表在 addChannel 时会打 INFO）
        ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME))
                .setLevel(ch.qos.logback.classic.Level.WARN);

        int target = Integer.getInteger("mo.target", 60_000);
        int ports = Integer.getInteger("mo.ports", 8);
        int basePort = Integer.getInteger("mo.basePort", 30_000);
        int workers = Integer.getInteger("mo.workers", Math.max(8, Runtime.getRuntime().availableProcessors()));
        int step = Integer.getInteger("mo.step", 5_000);

        UserChannelMap registry = new UserChannelMap();
        NettyProperties props = new NettyProperties();
        ReflectionTestUtils.setField(props, "multiDeviceEnabled", true);
        ReflectionTestUtils.setField(registry, "nettyProperties", props);
        HeartbeatTimeoutWheel heartbeatWheel = new HeartbeatTimeoutWheel(props, mock(ChannelCleanupHelper.class));
        heartbeatWheel.start();

        EventLoopGroup sBoss = new NioEventLoopGroup(1);
        EventLoopGroup sWorker = new NioEventLoopGroup(workers);
        EventLoopGroup cGroup = new NioEventLoopGroup(workers);
        List<Channel> serverChannels = new ArrayList<>();
        List<Channel> clientChannels = new ArrayList<>(target);

        try {
            // ---- 启动服务端：多端口 ----
            ServerBootstrap sb = new ServerBootstrap()
                    .group(sBoss, sWorker)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 4096)
                    .option(ChannelOption.SO_REUSEADDR, true)
                    .childOption(ChannelOption.ALLOCATOR, PooledByteBufAllocator.DEFAULT)
                    .childOption(ChannelOption.SO_RCVBUF, 4 * 1024)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(32 * 1024, 64 * 1024))
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline().addLast(new HttpServerCodec());
                            ch.pipeline().addLast(new HttpObjectAggregator(128 * 1024));
                            ch.pipeline().addLast(new WebSocketServerProtocolHandler("/im", "json", true, 64 * 1024));
                            ch.pipeline().addLast(WebSocketPostHandshakeHandler.INSTANCE);
                            ch.pipeline().addLast(new ServerBizHandler(registry, heartbeatWheel));
                        }
                    });
            for (int p = 0; p < ports; p++) {
                serverChannels.add(sb.bind(basePort + p).sync().channel());
            }

            // ---- 基线内存 ----
            long baseHeap = usedHeapAfterGc();

            // ---- 客户端爬坡 ----
            Bootstrap cb = new Bootstrap()
                    .group(cGroup)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 10_000)
                    .option(ChannelOption.TCP_NODELAY, true);

            int attempted = 0;
            int peak = 0;
            String stopReason = "达到目标连接数(未触及资源上限)";
            outer:
            while (attempted < target) {
                int batch = Math.min(step, target - attempted);
                int before = serverHandshakes.get();
                for (int i = 0; i < batch; i++) {
                    int port = basePort + (attempted % ports);
                    // 复刻服务端跳过鉴权，直接连 /im（真实服务端由 AuthHandler 剥离 query 后同样匹配 /im）
                    URI uri = URI.create("ws://127.0.0.1:" + port + "/im");
                    WebSocketClientHandshaker hs = WebSocketClientHandshakerFactory.newHandshaker(
                            uri, WebSocketVersion.V13, "json", true, new DefaultHttpHeaders(), 1 << 20);
                    try {
                        Channel ch = cb.handler(new ChannelInitializer<SocketChannel>() {
                            @Override
                            protected void initChannel(SocketChannel c) {
                                c.pipeline().addLast(new HttpClientCodec());
                                c.pipeline().addLast(new HttpObjectAggregator(1 << 20));
                                c.pipeline().addLast(new ClientHandshakeHandler(hs));
                            }
                        }).connect("127.0.0.1", port).sync().channel();
                        clientChannels.add(ch);
                        attempted++;
                    } catch (Exception e) {
                        stopReason = classifyStop(e.toString());
                        System.out.printf("[最大在线] 建连失败于 attempted=%,d: %s%n", attempted, e.toString());
                        break outer;
                    }
                }
                // 等本批握手在服务端登记稳定（至少完成本批 90%）
                boolean stable = awaitAtLeast(before + (int) (batch * 0.9), 20_000);
                peak = Math.max(peak, online.get());
                System.out.printf("[最大在线] 已建连=%,d 服务端在线=%,d 堆=%,dMB 直接内存=%,dMB%n",
                        attempted, online.get(), usedHeapMb(), usedDirectMb());
                if (!stable) {
                    stopReason = "握手未在超时内稳定(疑似 CPU/内存/事件循环达瓶颈)";
                    System.out.printf("[最大在线] 握手未在超时内稳定(疑似达上限), attempted=%,d serverOnline=%,d%n",
                            attempted, online.get());
                    break;
                }
            }

            // ---- 稳定后测量 ----
            Thread.sleep(2000);
            peak = Math.max(peak, online.get());
            long afterHeap = usedHeapAfterGc();
            int finalOnline = online.get();
            long heapPerConnBytes = finalOnline > 0 ? (afterHeap - baseHeap) * 1024L * 1024L / finalOnline : 0;

            // 本 JVM 内同时跑客户端+服务端，每连接堆开销含两端；服务端侧约为一半
            long serverHeapPerConn = Math.max(1, heapPerConnBytes / 2);
            long fdCapConns = 120_000; // 本机 kern.maxfilesperproc≈122880，服务端每连接 1 fd
            long heapBoundConnsPer4g = 4L * 1024 * 1024 * 1024 / serverHeapPerConn;

            System.out.println("================ Netty 最大在线实测 ================");
            System.out.printf("目标/实际建连 : %,d / %,d%n", target, attempted);
            System.out.printf("服务端在线峰值: %,d%n", peak);
            System.out.printf("稳定在线      : %,d%n", finalOnline);
            System.out.printf("堆基线/占用   : %,dMB / %,dMB (净增 %,dMB)%n", baseHeap, afterHeap, afterHeap - baseHeap);
            System.out.printf("Netty直接内存 : %,dMB (空闲连接已归还读缓冲)%n", usedDirectMb());
            System.out.printf("每连接堆开销  : ≈%,d B (含收发两端; 服务端侧≈%,d B)%n", heapPerConnBytes, serverHeapPerConn);
            System.out.printf("worker线程    : %d, 服务端口数: %d%n", workers, ports);
            System.out.println("---- 约束与外推 ----");
            System.out.printf("本次上限成因 : %s%n", stopReason);
            System.out.println("(注: 客户端+服务端同 JVM, 每连接占 2 个 fd; 本机每进程 fd 上限 122880 → 约 61k 连接是本测试的天花板)");
            System.out.printf("服务端外推   : 堆维度 ≈%,d 连接/4GB堆; fd维度 ≈%,d 连接(本机每进程fd上限, 服务端每连接1个fd)%n",
                    heapBoundConnsPer4g, fdCapConns);
            System.out.println("要测更高    : 服务端/客户端拆进程或使用多台压测机；本结果仅用于趋势，不能外推宣称生产百万达标");
            System.out.println("===================================================");
        } finally {
            for (Channel ch : clientChannels) if (ch.isActive()) ch.close();
            for (Channel ch : serverChannels) ch.close();
            cGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS);
            sWorker.shutdownGracefully(0, 2, TimeUnit.SECONDS);
            sBoss.shutdownGracefully(0, 2, TimeUnit.SECONDS);
            heartbeatWheel.shutdown();
        }
    }

    private static String classifyStop(String err) {
        String e = err == null ? "" : err.toLowerCase();
        if (e.contains("assign requested address")) {
            return "客户端临时端口耗尽(net.inet.ip.portrange)——压测机/OS 限制, 非服务端能力";
        }
        if (e.contains("too many open files") || e.contains("unable to create channel") || e.contains("emfile")) {
            return "文件描述符耗尽(每进程 fd 上限)——本测试因同 JVM 每连接占 2 个 fd 提前触顶, 非服务端逻辑瓶颈";
        }
        if (e.contains("outofmemory")) {
            return "内存不足(堆/直接内存)——需加大 -Xmx / -XX:MaxDirectMemorySize";
        }
        return "建连异常: " + err;
    }

    private boolean awaitAtLeast(int goal, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (serverHandshakes.get() >= goal) return true;
            Thread.sleep(50);
        }
        return serverHandshakes.get() >= goal;
    }

    private static long usedHeapMb() {
        Runtime r = Runtime.getRuntime();
        return (r.totalMemory() - r.freeMemory()) / 1024 / 1024;
    }

    private static long usedHeapAfterGc() throws InterruptedException {
        System.gc();
        Thread.sleep(300);
        System.gc();
        Thread.sleep(300);
        return usedHeapMb();
    }

    private static long usedDirectMb() {
        try {
            return PlatformDependent.usedDirectMemory() / 1024 / 1024;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 服务端：握手完成登记进注册表并计数。 */
    private final class ServerBizHandler extends ChannelInboundHandlerAdapter {
        private final UserChannelMap registry;
        private final HeartbeatTimeoutWheel heartbeatWheel;
        private static final AtomicInteger SEQ = new AtomicInteger();

        ServerBizHandler(UserChannelMap registry, HeartbeatTimeoutWheel heartbeatWheel) {
            this.registry = registry;
            this.heartbeatWheel = heartbeatWheel;
        }

        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
            if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
                String userId = "online-" + SEQ.incrementAndGet();
                ctx.channel().attr(AuthHandler.HEARTBEAT_STATE_ATTR).set(new ConnectionHeartbeatState(
                        (IMConstant.USER_CACHE_PREFIX + userId).getBytes(StandardCharsets.UTF_8), 0L));
                registry.addChannel(userId, ctx.channel(), IMDeviceType.WEB);
                heartbeatWheel.register(ctx.channel());
                online.incrementAndGet();
                serverHandshakes.incrementAndGet();
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            registry.removeByChannel(ctx.channel());
            online.decrementAndGet();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }

    /** 客户端：完成 WS 握手后保活。 */
    private static final class ClientHandshakeHandler extends SimpleChannelInboundHandler<Object> {
        private final WebSocketClientHandshaker handshaker;

        ClientHandshakeHandler(WebSocketClientHandshaker handshaker) {
            this.handshaker = handshaker;
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            handshaker.handshake(ctx.channel());
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (!handshaker.isHandshakeComplete() && msg instanceof FullHttpResponse resp) {
                handshaker.finishHandshake(ctx.channel(), resp);
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }
}
