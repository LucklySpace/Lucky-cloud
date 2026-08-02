package com.xy.lucky.connect.message.inbound;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.logging.trace.TraceContext;
import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * connect 入站消息分片调度器。
 * <p>MQ 投递是阻塞调用，必须从 Netty EventLoop 卸载，否则会拖垮同一 EventLoop 上其余连接的 IO。
 * 每个分片是一个单线程执行器 + 有界 FIFO 队列：同一会话键恒定落到同一分片，因而会话内保序
 * （A→B 与 B→A 来自不同 Channel、不同 EventLoop，靠分片亲和收敛到同一线程）；
 * 队列打满则快速拒绝，由调用方回执发送失败。</p>
 */
@Slf4j(topic = LogConstant.Message)
@Component
@EnableConfigurationProperties(InboundDispatcherProperties.class)
public class InboundMessageDispatcher implements SmartLifecycle {

    private static final int MAX_SHARDS = 64;
    private static final int MIN_QUEUE_CAPACITY = 64;
    private static final int MAX_QUEUE_CAPACITY = 65536;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final InboundDispatcherProperties properties;
    private final ClientUpstreamMessageProcessor processor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile ThreadPoolExecutor[] shards;
    private int shardCount;

    public InboundMessageDispatcher(InboundDispatcherProperties properties, ClientUpstreamMessageProcessor processor) {
        this.properties = properties;
        this.processor = processor;
    }

    public boolean dispatch(ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId, IMessageType messageType) {
        if (!properties.isEnabled()) {
            processor.process(ctx, message, userId, messageType);
            return true;
        }
        ThreadPoolExecutor[] current = shards;
        if (!isRunning() || current == null) {
            log.warn("connect inbound 调度器未运行，拒绝上行: userId={}, requestId={}", userId, message.getRequestId());
            return false;
        }

        int shard = processor.resolveShard(message, userId, shardCount);
        try {
            // 分片是原生 ThreadPoolExecutor(非 Spring Bean,BPP 不覆盖),此处显式传播 MDC:
            // 捕获 EventLoop 线程当前的链路上下文(由 ClientInboundMessageHandler 起链),在分片线程还原。
            current[shard].execute(TraceContext.wrap(() -> consume(shard, ctx, message, userId, messageType)));
            return true;
        } catch (RejectedExecutionException e) {
            log.warn("connect inbound 队列已满，拒绝上行: shard={}, userId={}, requestId={}",
                    shard, userId, message.getRequestId());
            return false;
        }
    }

    private void consume(int shard, ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId, IMessageType messageType) {
        try {
            processor.process(ctx, message, userId, messageType);
        } catch (Exception e) {
            log.error("connect inbound 消费异常: shard={}, requestId={}, err={}",
                    shard, message == null ? null : message.getRequestId(), e.getMessage(), e);
        }
    }

    @Override
    public synchronized void start() {
        if (!properties.isEnabled() || running.get()) {
            return;
        }

        shardCount = normalizeShardCount(properties.getShards());
        int queueCapacity = normalizeQueueCapacity(properties.getQueueCapacity());

        ThreadPoolExecutor[] started = new ThreadPoolExecutor[shardCount];
        for (int i = 0; i < shardCount; i++) {
            started[i] = newShardExecutor(i, queueCapacity);
        }
        shards = started;
        running.set(true);
        log.info("connect inbound 调度器启动完成: shards={}, queueCapacity={}", shardCount, queueCapacity);
    }

    @Override
    public synchronized void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        ThreadPoolExecutor[] current = shards;
        shards = null;
        if (current == null) {
            return;
        }
        // 先全部置为不再接收新任务，再统一等待，避免逐个串行等待放大停机耗时
        for (ThreadPoolExecutor executor : current) {
            executor.shutdown();
        }
        for (ThreadPoolExecutor executor : current) {
            try {
                if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    log.warn("connect inbound 分片停机超时，强制关闭");
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                executor.shutdownNow();
            }
        }
        log.info("connect inbound 调度器已停止");
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        return Integer.MIN_VALUE + 100;
    }

    /**
     * 单线程 + 有界 FIFO 队列：线程数必须恒为 1，分片内顺序依赖于此。
     * 队列满时 {@link ThreadPoolExecutor.AbortPolicy} 抛出异常，由 {@link #dispatch} 转成拒绝回执。
     */
    private ThreadPoolExecutor newShardExecutor(int shard, int queueCapacity) {
        return new ThreadPoolExecutor(
                1, 1,
                0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                runnable -> {
                    Thread thread = new Thread(runnable, "im-connect-inbound-" + shard);
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    static int normalizeShardCount(int requested) {
        int normalized = Math.min(MAX_SHARDS, Math.max(1, requested));
        if (normalized != requested) {
            log.warn("connect inbound 分片数 {} 超出 [1,{}]，已调整为 {}", requested, MAX_SHARDS, normalized);
        }
        return normalized;
    }

    static int normalizeQueueCapacity(int requested) {
        int normalized = Math.min(MAX_QUEUE_CAPACITY, Math.max(MIN_QUEUE_CAPACITY, requested));
        if (normalized != requested) {
            log.warn("connect inbound 队列容量 {} 超出 [{},{}]，已调整为 {}",
                    requested, MIN_QUEUE_CAPACITY, MAX_QUEUE_CAPACITY, normalized);
        }
        return normalized;
    }
}
