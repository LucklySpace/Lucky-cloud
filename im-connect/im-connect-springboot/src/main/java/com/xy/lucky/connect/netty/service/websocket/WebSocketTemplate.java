package com.xy.lucky.connect.netty.service.websocket;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.nacos.NacosRegistrationService;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.netty.ConnectHealthHandler;
import com.xy.lucky.connect.netty.ConnectionLimitHandler;
import com.xy.lucky.connect.netty.PerIpConnectionLimitHandler;
import com.xy.lucky.connect.netty.WebSocketPostHandshakeHandler;
import com.xy.lucky.connect.netty.factory.NettyEventLoopFactory;
import com.xy.lucky.connect.netty.service.AbstractRemoteServer;
import com.xy.lucky.connect.netty.service.CapacityPreflight;
import com.xy.lucky.connect.netty.service.websocket.codec.json.JsonMessageHandler;
import com.xy.lucky.connect.netty.service.websocket.codec.proto.ProtobufMessageHandler;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.*;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.ReadTimeoutHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * WebSocket 服务（基于 Netty）
 * - 支持多端口绑定
 * - 支持协议切换（json / proto）
 * - 启动阶段同步绑定端口，失败时阻止应用以半可用状态启动
 * - 使用 @ConfigurationProperties 配置类注入配置
 */
@Slf4j(topic = LogConstant.Netty)
@Component
public class WebSocketTemplate extends AbstractRemoteServer implements ApplicationRunner {

    // 静态初始化（类加载时执行，一次性）
    private static final Map<String, ChannelOutboundHandler> PROTOCOL_MAP;

    static {
        JsonMessageHandler jsonMessageHandler = new JsonMessageHandler();
        ProtobufMessageHandler protobufMessageHandler = new ProtobufMessageHandler();
        PROTOCOL_MAP = Map.of("json", jsonMessageHandler, "proto", protobufMessageHandler);
    }

    private final NettyProperties nettyProperties;
    private final AuthHandler authHandler;
    private final ConnectionLimitHandler connectionLimitHandler;
    private final PerIpConnectionLimitHandler perIpConnectionLimitHandler;
    private final ConnectHealthHandler connectHealthHandler;
    private final NacosRegistrationService nacosRegistrationService;

    public WebSocketTemplate(NettyProperties nettyProperties,
                             AuthHandler authHandler,
                             ConnectionLimitHandler connectionLimitHandler,
                             PerIpConnectionLimitHandler perIpConnectionLimitHandler,
                             ConnectHealthHandler connectHealthHandler,
                             NacosRegistrationService nacosRegistrationService) {
        super("WebSocket");
        this.nettyProperties = nettyProperties;
        this.authHandler = authHandler;
        this.connectionLimitHandler = connectionLimitHandler;
        this.perIpConnectionLimitHandler = perIpConnectionLimitHandler;
        this.connectHealthHandler = connectHealthHandler;
        this.nacosRegistrationService = nacosRegistrationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (nettyProperties.getWebsocket().isEnable()) {
            CapacityPreflight.validate(nettyProperties);
        }
        start();
    }

    private synchronized void start() {
        // 避免重复启动
        if (isReady()) {
            log.warn("WebSocket 已经处于运行状态，忽略重复启动请求");
            return;
        }

        // 从配置类获取配置
        NettyProperties.WebSocketConfig wsConfig = nettyProperties.getWebsocket();

        // 基本配置校验
        if (!wsConfig.isEnable()) {
            log.info("WebSocket 未启用（配置 netty.config.websocket.enable=false）");
            return;
        }
        List<Integer> webSocketPort = wsConfig.getPort();
        String protocolType = nettyProperties.getProtocol();
        boolean protocolKnown = PROTOCOL_MAP.containsKey(protocolType);
        ChannelOutboundHandler protocolHandler =
                PROTOCOL_MAP.getOrDefault(protocolType, PROTOCOL_MAP.get("proto"));
        if (!protocolKnown) {
            log.warn("未知 WebSocket 协议类型: {}, 使用默认 proto", protocolType);
        }

        // 初始化 Netty
        bootstrap = new ServerBootstrap();

        bossGroup = NettyEventLoopFactory.eventLoopGroup(
                nettyProperties.getBossThreadSize(), nettyProperties.getEventLoopIoRatio());

        workerGroup = NettyEventLoopFactory.eventLoopGroup(
                nettyProperties.getWorkThreadSize(), nettyProperties.getEventLoopIoRatio());

        bootstrap.group(bossGroup, workerGroup)
                // 设置服务端NIO通信类型
                .channel(NettyEventLoopFactory.serverSocketChannelClass())
                // 设置 TCP 参数，SO_BACKLOG 表示队列大小，用于处理临时的高并发连接请求，合理设置能避免拒绝服务
                .option(ChannelOption.SO_BACKLOG, nettyProperties.getSoBacklog())
                // 是否允许重用 Socket 地址，避免某些情况下的端口占用问题
                .option(ChannelOption.SO_REUSEADDR, true)
                // 对象池分配器：作用于每个连接(child)，而非监听 socket
                .childOption(ChannelOption.ALLOCATOR, PooledByteBufAllocator.DEFAULT)
                .childOption(ChannelOption.RCVBUF_ALLOCATOR, receiveBufferAllocator(
                        nettyProperties.getReceiveAllocatorInitialBytes(),
                        nettyProperties.getReceiveAllocatorMaxBytes()))
                // 是否开启 TCP 底层心跳机制 保持长连接状态，避免连接频繁断开重连
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                // TCP 默认开启 Nagle 算法，该算法的作用是尽可能发送大数据块，减少网络传输。TCP_NODELAY 参数控制是否启用 Nagle 算法；禁用 Nagle 算法，减少延迟，提高实时性
                .childOption(ChannelOption.TCP_NODELAY, true)
                // 出站写缓冲高/低水位：超过高水位 channel 变不可写，推送侧据此背压，防止慢消费者堆积 OOM
                .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(
                        nettyProperties.getWriteBufferLowWaterMark(), nettyProperties.getWriteBufferHighWaterMark()))
                // 设置 ChannelPipeline，也就是业务职责链，由处理的 Handler 串联而成，由 worker 线程池处理
                .childHandler(new ChannelInitializer<Channel>() {
                    @Override
                    protected void initChannel(Channel ch) {
                        ChannelPipeline pipeline = ch.pipeline();

                        // 过载保护：最大连接数护栏（管线首位，握手前即拒绝超限连接）
                        pipeline.addLast("conn-limit", connectionLimitHandler);
                        // 全局护栏之后、握手之前：每来源 IP 的并发/新建速率护栏（直连兜底；反代后让位边缘）。
                        // 由开关控制：关闭时根本不入 pipeline，零每连接开销。
                        if (nettyProperties.isPerIpLimitEnabled()) {
                            pipeline.addLast("per-ip-limit", perIpConnectionLimitHandler);
                        }

                        // 握手/鉴权阶段读空闲超时；鉴权成功后由 AuthHandler 移除，之后交由心跳治理
                        pipeline.addLast("handshake-timeout",
                                new ReadTimeoutHandler(nettyProperties.getHandshakeTimeoutSeconds()));

                        String wsPath = nettyProperties.getWebsocket().getPath();
                        // HTTP 编解码及聚合
                        pipeline.addLast("http-codec", new HttpServerCodec());
                        pipeline.addLast("aggregator",
                                new HttpObjectAggregator(nettyProperties.getHttpAggregatorMaxContentLength()));
                        // 健康探测：命中 GET /health 直接短路应答（供 im-system 运维监控探活/取实时连接数），其余透传
                        pipeline.addLast("health", connectHealthHandler);

                        // 权限/鉴权（自定义 handler）
                        pipeline.addLast("auth", authHandler);

                        // WebSocket 协议处理
                        pipeline.addLast("ws-protocol", new WebSocketServerProtocolHandler(wsPath, protocolType, true,
                                wsConfig.getMaxFramePayloadLength()));

                        pipeline.addLast("post-handshake-pruner", WebSocketPostHandshakeHandler.INSTANCE);

                        // 协议编解码器
                        pipeline.addLast("protocol", protocolHandler);
                    }
                });

        // SO_RCVBUF 只在显式配置(>0)时才设置：一旦设置就会关闭该 socket 的内核自动调优，
        // 把缓冲区钉死在固定值上。海量空闲连接场景下自动调优更省内存，故默认不设。
        applyFixedReceiveBufferIfConfigured(bootstrap, nettyProperties.getReceiveBufferBytes());

        bindPorts(webSocketPort);
        nacosRegistrationService.registerWebsocketPorts(getBoundPorts());
        markReady();
        log.info("WebSocket 服务器启动完毕: ports={}, protocol={}, backlog={}, rcvbuf={}, aggregator={}, frameMax={}",
                getBoundPorts(),
                protocolKnown ? protocolType : "proto",
                nettyProperties.getSoBacklog(),
                nettyProperties.getReceiveBufferBytes(),
                nettyProperties.getHttpAggregatorMaxContentLength(),
                wsConfig.getMaxFramePayloadLength());
    }
}
