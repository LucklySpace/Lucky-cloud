package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.netty.service.tcp.TCPSocketTemplate;
import com.xy.lucky.connect.netty.service.websocket.WebSocketTemplate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 在 Spring 停止 Redis/RabbitMQ 等基础设施连接之前，先停止接入和连接相关的后台任务。
 *
 * <p>Netty 服务原先只依赖 {@code @PreDestroy}，但 {@link SmartLifecycle} Bean 会先进入 stop 阶段，
 * 导致 Redis 连接工厂已经停止后，最后一批 Channel 才触发路由清理。使用最高 phase 可保证先关接入、
 * 刷完心跳队列并等待路由清理执行器，再允许基础设施进入停止阶段。</p>
 */
@Slf4j
@Component
public class ConnectShutdownLifecycle implements SmartLifecycle {

    private static final long CLEANUP_WAIT_SECONDS = 15L;

    private final WebSocketTemplate webSocketTemplate;
    private final TCPSocketTemplate tcpSocketTemplate;
    private final RouteHeartbeatBatcher heartbeatBatcher;
    private final ExecutorService routeCleanupExecutor;
    private final AtomicBoolean running = new AtomicBoolean();

    public ConnectShutdownLifecycle(WebSocketTemplate webSocketTemplate,
                                    TCPSocketTemplate tcpSocketTemplate,
                                    RouteHeartbeatBatcher heartbeatBatcher,
                                    @Qualifier("routeCleanupExecutor") ExecutorService routeCleanupExecutor) {
        this.webSocketTemplate = webSocketTemplate;
        this.tcpSocketTemplate = tcpSocketTemplate;
        this.heartbeatBatcher = heartbeatBatcher;
        this.routeCleanupExecutor = routeCleanupExecutor;
    }

    @Override
    public void start() {
        running.set(true);
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        log.info("开始按依赖顺序停止 im-connect 接入层");
        webSocketTemplate.shutdown();
        tcpSocketTemplate.shutdown();
        heartbeatBatcher.stop();
        routeCleanupExecutor.shutdown();
        try {
            if (!routeCleanupExecutor.awaitTermination(CLEANUP_WAIT_SECONDS, TimeUnit.SECONDS)) {
                log.warn("路由清理执行器在 {} 秒内未完成，剩余路由交由 TTL 兜底", CLEANUP_WAIT_SECONDS);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            log.warn("等待路由清理执行器停止时被中断，剩余路由交由 TTL 兜底");
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
