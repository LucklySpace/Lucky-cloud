package com.xy.lucky.connect.netty.service.tcp;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.nacos.NacosRegistrationService;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.netty.ConnectionLimitHandler;
import com.xy.lucky.connect.netty.factory.NettyEventLoopFactory;
import com.xy.lucky.connect.netty.service.AbstractRemoteServer;
import com.xy.lucky.connect.netty.service.CapacityPreflight;
import com.xy.lucky.connect.netty.service.tcp.codec.json.TcpJsonMessageHandler;
import com.xy.lucky.connect.netty.service.tcp.codec.proto.TcpProtobufMessageHandler;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.*;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.timeout.ReadTimeoutHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * TCP 服务器模板（支持 JSON / Protobuf 协议）
 * <p>
 * - 支持多端口绑定
 * - 支持协议切换（json / proto）
 * - 启动阶段同步绑定端口，失败时阻止应用以半可用状态启动
 * - 使用长度字段帧解码器实现粘包拆包
 * <p>
 * 协议格式
 * +--------+----------------+
 * | Length |    Payload     |
 * | 4 bytes|   N bytes      |
 * +--------+----------------+
 */
@Slf4j(topic = LogConstant.Netty)
@Component
public class TCPSocketTemplate extends AbstractRemoteServer implements ApplicationRunner {

    // 静态初始化协议处理器
    private static final Map<String, ChannelHandler> PROTOCOL_MAP;

    static {
        TcpJsonMessageHandler jsonHandler = new TcpJsonMessageHandler();
        TcpProtobufMessageHandler protobufHandler = new TcpProtobufMessageHandler();
        PROTOCOL_MAP = Map.of("json", jsonHandler, "proto", protobufHandler);
    }

    private final NettyProperties nettyProperties;
    private final AuthHandler authHandler;
    private final ConnectionLimitHandler connectionLimitHandler;
    private final NacosRegistrationService nacosRegistrationService;

    public TCPSocketTemplate(NettyProperties nettyProperties,
                             AuthHandler authHandler,
                             ConnectionLimitHandler connectionLimitHandler,
                             NacosRegistrationService nacosRegistrationService) {
        super("TCP");
        this.nettyProperties = nettyProperties;
        this.authHandler = authHandler;
        this.connectionLimitHandler = connectionLimitHandler;
        this.nacosRegistrationService = nacosRegistrationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (nettyProperties.getTcp().isEnable()) {
            CapacityPreflight.validate(nettyProperties);
        }
        start();
    }

    private synchronized void start() {
        // 避免重复启动
        if (isReady()) {
            log.warn("TCP Server 已经处于运行状态，忽略重复启动请求");
            return;
        }

        // 从配置类获取配置
        NettyProperties.TcpConfig tcpConfig = nettyProperties.getTcp();

        // 基本配置校验
        if (!tcpConfig.isEnable()) {
            log.info("TCP 服务器未启用（配置 netty.config.tcp.enable=false）");
            return;
        }
        List<Integer> tcpPorts = tcpConfig.getPort();

        // 初始化 Netty
        bootstrap = new ServerBootstrap();

        bossGroup = NettyEventLoopFactory.eventLoopGroup(
                nettyProperties.getBossThreadSize(), nettyProperties.getEventLoopIoRatio());
        workerGroup = NettyEventLoopFactory.eventLoopGroup(
                nettyProperties.getWorkThreadSize(), nettyProperties.getEventLoopIoRatio());

        bootstrap.group(bossGroup, workerGroup)
                // 设置服务端 NIO 通信类型
                .channel(NettyEventLoopFactory.serverSocketChannelClass())
                // TCP 参数配置
                .option(ChannelOption.SO_BACKLOG, nettyProperties.getSoBacklog())
                .option(ChannelOption.SO_REUSEADDR, true)
                // 子 Channel 配置（作用于已建立的连接）
                .childOption(ChannelOption.ALLOCATOR, PooledByteBufAllocator.DEFAULT)
                .childOption(ChannelOption.RCVBUF_ALLOCATOR, receiveBufferAllocator(
                        nettyProperties.getReceiveAllocatorInitialBytes(),
                        nettyProperties.getReceiveAllocatorMaxBytes()))
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childOption(ChannelOption.TCP_NODELAY, true)
                // 出站写缓冲高/低水位：超过高水位 channel 变不可写，推送侧据此背压，防止慢消费者堆积 OOM
                .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(
                        nettyProperties.getWriteBufferLowWaterMark(), nettyProperties.getWriteBufferHighWaterMark()))
                .childHandler(new ChannelInitializer<Channel>() {
                    @Override
                    protected void initChannel(Channel ch) {
                        ChannelPipeline pipeline = ch.pipeline();

                        String protocolType = nettyProperties.getProtocol();

                        // 过载保护：最大连接数护栏（管线首位，握手前即拒绝超限连接）
                        pipeline.addLast("conn-limit", connectionLimitHandler);

                        // 握手/鉴权阶段读空闲超时；鉴权成功后由 AuthHandler 移除，之后交由心跳治理
                        pipeline.addLast("handshake-timeout",
                                new ReadTimeoutHandler(nettyProperties.getHandshakeTimeoutSeconds()));

                        // 帧解码器：处理 TCP 粘包/拆包
                        pipeline.addLast("frameDecoder", new LengthFieldBasedFrameDecoder(
                                nettyProperties.getTcp().getMaxFrameLength(), 0, 4, 0, 4));

                        // 帧编码器：在发送数据前添加 4 字节长度
                        pipeline.addLast("frameEncoder", new LengthFieldPrepender(4));

                        pipeline.addLast("auth", authHandler);

                        ChannelHandler handler = PROTOCOL_MAP.getOrDefault(protocolType, PROTOCOL_MAP.get("json"));
                        pipeline.addLast("protocol", handler);

                        log.debug("TCP Channel 初始化完成 序列化协议：{}", protocolType);

                        if (!PROTOCOL_MAP.containsKey(protocolType)) {
                            log.warn("未知协议类型: {}, 使用默认 json", protocolType);
                        }
                    }
                });

        // 见 AbstractRemoteServer#applyFixedReceiveBufferIfConfigured：默认不设，保留内核自动调优
        applyFixedReceiveBufferIfConfigured(bootstrap, nettyProperties.getReceiveBufferBytes());

        bindPorts(tcpPorts);
        nacosRegistrationService.registerTcpPorts(getBoundPorts());
        markReady();
        log.info("TCP 服务器启动完毕: ports={}, protocol={}, backlog={}, rcvbuf={}, frameMax={}",
                getBoundPorts(),
                nettyProperties.getProtocol(),
                nettyProperties.getSoBacklog(),
                nettyProperties.getReceiveBufferBytes(),
                nettyProperties.getTcp().getMaxFrameLength());
    }
}
