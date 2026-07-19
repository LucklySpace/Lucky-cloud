package com.xy.lucky.live.netty.service;

import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.constant.LogConstant;
import com.xy.lucky.live.nacos.NacosRegistrationService;
import com.xy.lucky.live.netty.LiveAuthHandler;
import com.xy.lucky.live.netty.LiveChatServerHandler;
import com.xy.lucky.live.netty.service.codec.MessageDecoder;
import com.xy.lucky.live.netty.service.codec.MessageEncoder;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.util.concurrent.DefaultThreadFactory;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.stream.ChunkedWriteHandler;
import io.netty.handler.timeout.IdleStateHandler;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * WebSocket 信令服务器。
 *
 * <p>用 {@link ApplicationRunner} 在 Spring 上下文就绪后启动（此时 Nacos {@code NamingService} 已可用），
 * <b>非阻塞</b>绑定所有端口（Netty 事件循环线程为非守护线程，自然维持 JVM 存活），绑定成功后经
 * {@link NacosRegistrationService} 把 WS 端口注册进 Nacos。停机时 {@link PreDestroy} 优雅关闭线程组。</p>
 *
 * <p>注：旧实现在 {@code @PostConstruct} 里 {@code closeFuture().sync()} 阻塞，会拖死 Spring 启动且只能绑第一个端口，
 * 已在本次迁移一并修复。</p>
 */
@Slf4j(topic = LogConstant.NETTY)
@Component
public class LiveChatServer implements ApplicationRunner {

    @Value("${lucky.im.live.netty.config.websocket.port}")
    private List<Integer> webSocketPort;

    @Value("${lucky.im.live.netty.config.heartBeatTime:30000}")
    private Integer heartBeatTime;

    /** boss 只做 accept，1 足够；worker 0 = Netty 默认（2×核）。yml 里配了值则以 yml 为准——此前这两项配置是死的。 */
    @Value("${lucky.im.live.netty.config.bossThreadSize:1}")
    private Integer bossThreadSize;

    @Value("${lucky.im.live.netty.config.workThreadSize:0}")
    private Integer workThreadSize;

    @Autowired
    private NacosRegistrationService nacosRegistrationService;

    @Autowired
    private LiveChatServerHandler liveChatServerHandler;

    @Autowired
    private LiveAuthHandler liveAuthHandler;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;

    @Override
    public void run(ApplicationArguments args) {
        start();
    }

    public void start() {
        bossGroup = new NioEventLoopGroup(bossThreadSize, new DefaultThreadFactory("im-live-boss"));
        workerGroup = new NioEventLoopGroup(workThreadSize, new DefaultThreadFactory("im-live-worker"));

        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                // 信令帧小而频：关 Nagle 降延迟；保活兜底探测半开连接；backlog 抗突发握手
                .option(ChannelOption.SO_BACKLOG, 1024)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ChannelPipeline pipeline = ch.pipeline();
                        pipeline.addLast("http-codec", new HttpServerCodec());
                        pipeline.addLast("aggregator", new HttpObjectAggregator(65535));
                        pipeline.addLast("http-chunked", new ChunkedWriteHandler());
                        // 握手鉴权：验 JWT、绑 userId、抹掉 query（下游按严格路径匹配）
                        pipeline.addLast("auth", liveAuthHandler);
                        pipeline.addLast(new WebSocketServerProtocolHandler(Constants.WS_PATH));
                        pipeline.addLast("encode", new MessageEncoder());
                        pipeline.addLast("decode", new MessageDecoder());
                        pipeline.addLast(new IdleStateHandler(0, 0, heartBeatTime, TimeUnit.MILLISECONDS));
                        pipeline.addLast(liveChatServerHandler);
                    }
                });

        List<Integer> boundPorts = new ArrayList<>();
        for (Integer port : webSocketPort) {
            try {
                // 非阻塞：只等 bind 完成，不等 closeFuture（否则拖死启动线程、只能绑第一个端口）
                ChannelFuture future = bootstrap.bind(port).sync();
                if (future.isSuccess()) {
                    boundPorts.add(port);
                    log.info("im-live WebSocket 信令服务器已启动: port={}", port);
                }
            } catch (Exception e) {
                log.error("im-live WebSocket 端口绑定失败: port={}", port, e);
            }
        }

        // 绑定成功后统一把 WS 端口注册到 Nacos，供网关 lb:ws://im-live 路由
        nacosRegistrationService.registerWebsocketPorts(boundPorts);
    }

    @PreDestroy
    public void stop() {
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        log.info("im-live WebSocket 信令服务器已优雅关闭");
    }
}
