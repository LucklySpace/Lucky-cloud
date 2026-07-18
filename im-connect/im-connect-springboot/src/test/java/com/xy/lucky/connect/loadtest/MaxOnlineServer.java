package com.xy.lucky.connect.loadtest;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.netty.WebSocketPostHandshakeHandler;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.util.internal.PlatformDependent;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 独立的 Netty WS 接入层<b>服务端进程</b>，用于跨机压测（把服务端与压测客户端拆到两台机器，
 * 各自独享 fd/临时端口预算，压出服务端真实的 fd/内存上限）。
 * <p>
 * 复刻 {@code WebSocketTemplate} 的关键配置（childOption 水位/缓冲 + 管线），握手完成后注册进
 * 真实 {@link UserChannelMap}，反映每连接真实内存；略去 JWT/MQ（不影响空闲最大在线）。
 * 绑定 0.0.0.0 多端口，便于另一台机器上的 {@link WsLoadClient} 跨端口分摊连接、绕过单端口临时端口约束。
 * <p>运行（在服务端机器）：
 * <pre>
 * # 计算 classpath（一次）：
 * mvn -o -pl im-connect/im-connect-springboot dependency:build-classpath -Dmdep.outputFile=/tmp/cp.txt -q
 * # 放开 fd 后启动（macOS 例）：
 * sudo sysctl -w kern.maxfiles=2000000 kern.maxfilesperproc=2000000
 * ulimit -n 2000000
 * java -Xmx16g -XX:MaxDirectMemorySize=8g \
 *   -cp "im-connect/im-connect-springboot/target/test-classes:im-connect/im-connect-springboot/target/classes:$(cat /tmp/cp.txt)" \
 *   -Dmo.ports=32 -Dmo.basePort=30000 com.xy.lucky.connect.loadtest.MaxOnlineServer
 * </pre>
 * 客户端机器指向本机 LAN IP（启动时会打印），端口 30000..30000+ports-1。
 */
public final class MaxOnlineServer {

    private static final AtomicInteger ONLINE = new AtomicInteger();
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static volatile int peak = 0;

    public static void main(String[] args) throws Exception {
        int ports = Integer.getInteger("mo.ports", 32);
        int basePort = Integer.getInteger("mo.basePort", 30000);
        int workers = Integer.getInteger("mo.workers", Runtime.getRuntime().availableProcessors() * 2);
        String bind = System.getProperty("mo.bind", "0.0.0.0");

        UserChannelMap registry = new UserChannelMap();
        NettyProperties props = new NettyProperties();
        ReflectionTestUtils.setField(props, "multiDeviceEnabled", true);
        ReflectionTestUtils.setField(registry, "nettyProperties", props);

        EventLoopGroup boss = new NioEventLoopGroup(1);
        EventLoopGroup worker = new NioEventLoopGroup(workers);
        List<Channel> serverChannels = new ArrayList<>();

        ServerBootstrap sb = new ServerBootstrap()
                .group(boss, worker)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, 8192)
                .option(ChannelOption.SO_REUSEADDR, true)
                .childOption(ChannelOption.ALLOCATOR, PooledByteBufAllocator.DEFAULT)
                .childOption(ChannelOption.SO_RCVBUF, 4 * 1024)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(32 * 1024, 64 * 1024))
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        WebSocketServerProtocolConfig cfg = WebSocketServerProtocolConfig.newBuilder()
                                .websocketPath("/im")
                                .subprotocols("json")
                                .checkStartsWith(true)          // 容忍 /im?token=...&deviceType=... 带 query
                                .handleCloseFrames(true)
                                .build();
                        ch.pipeline().addLast(new HttpServerCodec());
                        ch.pipeline().addLast(new HttpObjectAggregator(128 * 1024));
                        ch.pipeline().addLast(new WebSocketServerProtocolHandler(cfg));
                        ch.pipeline().addLast(WebSocketPostHandshakeHandler.INSTANCE);
                        ch.pipeline().addLast(new BizHandler(registry));
                    }
                });

        for (int p = 0; p < ports; p++) {
            serverChannels.add(sb.bind(bind, basePort + p).sync().channel());
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.printf("%n[SERVER 关闭] 峰值在线=%,d 当前在线=%,d%n", peak, ONLINE.get());
            worker.shutdownGracefully();
            boss.shutdownGracefully();
        }));

        System.out.println("================ MaxOnlineServer READY ================");
        System.out.printf("bind=%s ports=%d..%d workers=%d%n", bind, basePort, basePort + ports - 1, workers);
        System.out.println("LAN 地址(客户端用这些之一):");
        for (String ip : lanIPv4()) System.out.println("  ws://" + ip + ":" + basePort + "/im   (端口 " + basePort + ".." + (basePort + ports - 1) + ")");
        System.out.println("每 2s 打印一次在线/内存; Ctrl-C 结束。");
        System.out.println("======================================================");

        // 周期打印
        while (true) {
            Thread.sleep(2000);
            Runtime r = Runtime.getRuntime();
            long heapMb = (r.totalMemory() - r.freeMemory()) / 1024 / 1024;
            long directMb = safeDirectMb();
            int now = ONLINE.get();
            if (now > peak) peak = now;
            System.out.printf("[SERVER] 在线=%,d(峰值 %,d) 堆=%,dMB 直接内存=%,dMB%n", now, peak, heapMb, directMb);
        }
    }

    private static long safeDirectMb() {
        try {
            return PlatformDependent.usedDirectMemory() / 1024 / 1024;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static List<String> lanIPv4() {
        List<String> ips = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) ips.add(a.getHostAddress());
                }
            }
        } catch (Exception ignore) {
            // ignore
        }
        if (ips.isEmpty()) ips.add("<本机LAN_IP>");
        return ips;
    }

    private static final class BizHandler extends ChannelInboundHandlerAdapter {
        private final UserChannelMap registry;

        BizHandler(UserChannelMap registry) {
            this.registry = registry;
        }

        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
            if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
                String userId = "online-" + SEQ.incrementAndGet();
                ctx.channel().attr(AuthHandler.HEARTBEAT_STATE_ATTR).set(new ConnectionHeartbeatState(
                        (IMConstant.USER_CACHE_PREFIX + userId).getBytes(StandardCharsets.UTF_8), 0L));
                registry.addChannel(userId, ctx.channel(), IMDeviceType.WEB);
                ONLINE.incrementAndGet();
            }
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            // 收到上行消息即回 ACK(code=301, 同 requestId)，供客户端测量往返时延/吞吐。
            // 注意：这是 transport + 分发回执的近似，不含真实 MQ 发布确认。
            if (msg instanceof io.netty.handler.codec.http.websocketx.TextWebSocketFrame frame) {
                try {
                    String reqId = extractRequestId(frame.text());
                    ctx.writeAndFlush(new io.netty.handler.codec.http.websocketx.TextWebSocketFrame(
                            "{\"code\":301,\"requestId\":\"" + reqId + "\"}"), ctx.voidPromise());
                } finally {
                    io.netty.util.ReferenceCountUtil.release(frame);
                }
            } else {
                ctx.fireChannelRead(msg);
            }
        }

        private String extractRequestId(String json) {
            int i = json.indexOf("\"requestId\":\"");
            if (i < 0) return "";
            int start = i + 13;
            int end = json.indexOf('"', start);
            return end > start ? json.substring(start, end) : "";
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            registry.removeByChannel(ctx.channel());
            ONLINE.decrementAndGet();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }
}
