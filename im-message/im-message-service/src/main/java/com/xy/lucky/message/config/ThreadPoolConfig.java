package com.xy.lucky.message.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ConcurrentTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 高性能线程池配置
 * <p>
 * 特性：
 * 1. 虚拟线程池（JDK 21+）用于 I/O 密集型任务
 * 2. 固定线程池用于 CPU 密集型任务
 * 3. 自定义拒绝策略和监控
 */
@Slf4j
@Configuration
@EnableAsync
@EnableScheduling
public class ThreadPoolConfig {

    @Value("${thread-pool.io-max-size:200}")
    private int ioMaxSize;

    @Value("${thread-pool.message-push-queue-capacity:20000}")
    private int messagePushQueueCapacity;

    @Value("${thread-pool.outbox-confirm-queue-capacity:20000}")
    private int outboxConfirmQueueCapacity;

    @Value("${thread-pool.scheduled-size:4}")
    private int scheduledSize;

    /**
     * 主虚拟线程池（@Primary，用于 @Async 默认和 I/O 密集型任务）
     * <p>
     * 虚拟线程适合：
     * - 网络 I/O（Redis、Dubbo 调用）
     * - 数据库操作
     * - MQ 消息发送
     */
    @Bean
    @Primary
    public Executor virtualThreadExecutor() {
        ThreadFactory factory = Thread.ofVirtual()
                .name("im-virtual-", 1)
                .uncaughtExceptionHandler((thread, throwable) -> {
                    log.error("虚拟线程[{}]未捕获异常: {}", thread.getName(), throwable.getMessage(), throwable);
                })
                .factory();

        return Executors.newThreadPerTaskExecutor(factory);
    }

    /**
     * 异步任务执行器（@Async 指定 "asyncTaskExecutor" 使用）
     */
    @Bean("asyncTaskExecutor")
    public TaskExecutor asyncTaskExecutor() {
        return new ConcurrentTaskExecutor(virtualThreadExecutor());
    }

    /**
     * 消息推送专用线程池
     * <p>
     * 特点：
     * - 有界队列防止内存溢出
     * - 自定义拒绝策略记录被拒绝的任务
     */
    @Bean("messagePushExecutor")
    public ExecutorService messagePushExecutor() {
        // 拒绝策略：仅记录并丢弃，绝不用调用者线程内联执行。
        // 该池的提交方常是 RabbitMQ 确认线程 / 重试时间轮线程，内联 r.run() 会阻塞确认回调与
        // 重试推进，放大过载。被丢弃的分发任务对应的 outbox 记录仍为 pending，
        // 由编排器的 recoverPendingOutbox 定时补投兜底，不丢消息。
        return boundedIoPool("im-push-", messagePushQueueCapacity,
                "消息推送任务被拒绝并丢弃(将由 outbox 恢复补投)");
    }

    /**
     * Broker 发布确认回调专用线程池（{@code DefaultMessageLifecycleOrchestrator.send} 的 whenCompleteAsync）。
     * <p>
     * 独立成池的原因：确认回调里要做 outbox 状态推进（markSent/markDlx，Dubbo RPC）与离线落库，
     * 此前以 {@code whenComplete} 同步跑在<b>Kafka producer 网络(sender)线程 / RabbitMQ 确认线程</b>上，
     * 一次慢 RPC 就会卡住整个 producer 的收发与后续所有确认，把下游抖动放大成全局发布停摆。
     * 不复用 messagePushExecutor：其线程被分发 worker 长期占用，且重试时间轮也在上面调度，与确认回调争抢
     * 会让「发→确认→推进」互相拖慢。拒绝即丢弃并告警：被丢的确认对应 outbox 仍为 PENDING，由
     * recoverPendingOutbox 补投兜底（at-least-once，客户端按 messageId 去重）。
     */
    @Bean("outboxConfirmExecutor")
    public ExecutorService outboxConfirmExecutor() {
        return boundedIoPool("im-confirm-", outboxConfirmQueueCapacity,
                "发布确认回调被拒绝并丢弃(outbox 仍为 PENDING，将由恢复补投)");
    }

    /**
     * 有界 I/O 型平台线程池：core=2×CPU、max=io-max-size、有界队列、拒绝仅告警丢弃（绝不 CallerRuns）。
     */
    private ExecutorService boundedIoPool(String threadPrefix, int queueCapacity, String rejectMessage) {
        int coreSize = Runtime.getRuntime().availableProcessors() * 2;
        int maxSize = Math.max(coreSize, ioMaxSize);

        AtomicInteger threadCounter = new AtomicInteger(0);
        ThreadFactory threadFactory = r -> {
            Thread t = new Thread(r, threadPrefix + threadCounter.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
        RejectedExecutionHandler rejectedHandler = (r, executor) -> log.warn(
                "{}: queueSize={}, activeCount={}, poolSize={}", rejectMessage,
                executor.getQueue().size(), executor.getActiveCount(), executor.getPoolSize());

        return new ThreadPoolExecutor(
                coreSize,
                maxSize,
                30L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(Math.max(1000, queueCapacity)),
                threadFactory,
                rejectedHandler
        );
    }

    /**
     * 定时任务线程池
     */
    @Bean("scheduledExecutor")
    public ScheduledExecutorService scheduledExecutor() {
        return Executors.newScheduledThreadPool(Math.max(2, scheduledSize), r -> {
            Thread t = new Thread(r, "im-scheduled");
            t.setDaemon(true);
            return t;
        });
    }

}
