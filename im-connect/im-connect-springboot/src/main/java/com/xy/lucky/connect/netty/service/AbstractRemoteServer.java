package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.LogConstant;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.AdaptiveRecvByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.RecvByteBufAllocator;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Netty 接入服务器的公共生命周期。
 *
 * <p>只抽取 WebSocket/TCP 完全相同的部分：端口校验与原子绑定、监听 Channel 管理、
 * EventLoop 优雅关闭和接收缓冲配置。协议 Pipeline 仍由各自实现负责。</p>
 */
@Slf4j(topic = LogConstant.Netty)
public abstract class AbstractRemoteServer {

    private final String serverName;
    private final AtomicBoolean ready = new AtomicBoolean(false);
    private final ConcurrentHashMap<Integer, Channel> listenerChannels = new ConcurrentHashMap<>();

    protected ServerBootstrap bootstrap;
    protected EventLoopGroup bossGroup;
    protected EventLoopGroup workerGroup;

    protected AbstractRemoteServer(String serverName) {
        this.serverName = serverName;
    }

    /**
     * 绑定全部配置端口。任一端口失败会关闭本轮已绑定端口，避免服务以不完整配置继续运行。
     */
    protected final void bindPorts(List<Integer> configuredPorts) {
        List<Integer> ports = validatePorts(configuredPorts);
        try {
            for (Integer port : ports) {
                Channel channel = bootstrap.bind(new InetSocketAddress(port)).sync().channel();
                listenerChannels.put(port, channel);
                channel.closeFuture().addListener((ChannelFutureListener) ignored -> {
                    listenerChannels.remove(port, channel);
                    log.info("{} 监听端口已关闭: {}", serverName, port);
                });
                log.info("{} 端口绑定成功: {}", serverName, port);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            shutdown();
            throw new IllegalStateException(serverName + " 端口绑定被中断", interrupted);
        } catch (RuntimeException failure) {
            shutdown();
            throw new IllegalStateException(serverName + " 端口绑定失败", failure);
        }
    }

    protected final void markReady() {
        if (listenerChannels.isEmpty()) {
            throw new IllegalStateException(serverName + " 没有已绑定端口");
        }
        ready.set(true);
    }

    protected final RecvByteBufAllocator receiveBufferAllocator(int initialBytes, int maxBytes) {
        int max = Math.max(1024, maxBytes);
        int initial = Math.min(max, Math.max(256, initialBytes));
        return new AdaptiveRecvByteBufAllocator(256, initial, max);
    }

    /**
     * 仅在显式配置正值时才设置 SO_RCVBUF。
     *
     * <p>一旦设置该选项，内核就会关闭这条 socket 的接收缓冲自动调优（{@code tcp_moderate_rcvbuf}），
     * 缓冲区被钉死在固定值上，无论连接是否空闲。对"海量空闲长连接 + 偶发小包"的 IM 负载，
     * 自动调优（从 {@code tcp_rmem} 最小值起步、按需增长、空闲回落）在内存上严格更优；
     * 百万连接尺度上固定 16KB 与自动调优的差距是 GB 量级，十亿尺度上是 TB 量级。</p>
     *
     * @param bytes 配置值；{@code <= 0} 表示交给内核自动调优
     */
    protected final void applyFixedReceiveBufferIfConfigured(ServerBootstrap bootstrap, int bytes) {
        if (bytes > 0) {
            bootstrap.childOption(ChannelOption.SO_RCVBUF, bytes);
            log.info("{} 已固定 SO_RCVBUF={} 字节（已关闭内核接收缓冲自动调优）", serverName, bytes);
        }
    }

    @PreDestroy
    public final synchronized void shutdown() {
        boolean wasReady = ready.getAndSet(false);
        if (wasReady || !listenerChannels.isEmpty()) {
            log.info("正在关闭 {} 服务", serverName);
        }

        listenerChannels.forEach((port, channel) -> closeChannel(port, channel));
        listenerChannels.clear();
        shutdownGroup(bossGroup);
        shutdownGroup(workerGroup);
        bossGroup = null;
        workerGroup = null;
        bootstrap = null;

        if (wasReady) {
            log.info("{} 服务已关闭", serverName);
        }
    }

    public final boolean isReady() {
        return ready.get();
    }

    public final List<Integer> getBoundPorts() {
        return listenerChannels.keySet().stream().sorted().toList();
    }

    static List<Integer> validatePorts(List<Integer> configuredPorts) {
        if (configuredPorts == null || configuredPorts.isEmpty()) {
            throw new IllegalArgumentException("至少配置一个监听端口");
        }

        Set<Integer> seen = new HashSet<>(configuredPorts.size());
        for (Integer port : configuredPorts) {
            if (port == null || port < 1 || port > 65535) {
                throw new IllegalArgumentException("非法监听端口: " + port);
            }
            if (!seen.add(port)) {
                throw new IllegalArgumentException("重复监听端口: " + port);
            }
        }
        return List.copyOf(configuredPorts);
    }

    private void closeChannel(int port, Channel channel) {
        if (channel == null || !channel.isOpen()) {
            return;
        }
        try {
            ChannelFuture close = channel.close();
            close.awaitUninterruptibly();
        } catch (RuntimeException failure) {
            log.warn("关闭 {} 端口失败: {}", port, failure.getMessage());
        }
    }

    private void shutdownGroup(EventLoopGroup group) {
        if (group != null && !group.isShuttingDown()) {
            group.shutdownGracefully().syncUninterruptibly();
        }
    }
}
