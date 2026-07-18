package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.count.PortConnectionCounterTemplate;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerFieldUpdater;
import java.util.concurrent.atomic.AtomicLongFieldUpdater;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 轻量级心跳超时检测时间轮。
 */
@Slf4j(topic = LogConstant.HeartBeat)
@Component
@RequiredArgsConstructor
public class HeartbeatTimeoutWheel {

    private static final int WHEEL_SIZE = 512;
    private static final int WHEEL_MASK = WHEEL_SIZE - 1;
    private static final long EXPIRED = Long.MIN_VALUE;
    private static final AttributeKey<TimeoutState> TIMEOUT_STATE =
            AttributeKey.valueOf("im_heartbeat_timeout_wheel_state");

    private final NettyProperties nettyProperties;
    private final ChannelCleanupHelper cleanupHelper;

    private final AtomicLong currentTick = new AtomicLong();
    private final AtomicLong trackedConnections = new AtomicLong();
    private final List<WheelBucket> buckets = new ArrayList<>(WHEEL_SIZE);
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ScheduledExecutorService scheduler;
    private long tickMs;
    private long timeoutTicks;

    @PostConstruct
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        if (buckets.isEmpty()) {
            for (int i = 0; i < WHEEL_SIZE; i++) {
                buckets.add(new WheelBucket());
            }
        }

        this.tickMs = resolveTickMs(nettyProperties.getHeartBeatTime());
        this.timeoutTicks = Math.max(1L, (nettyProperties.getHeartBeatTime() + tickMs - 1L) / tickMs);

        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "im-heartbeat-wheel");
            thread.setDaemon(true);
            return thread;
        };
        this.scheduler = Executors.newSingleThreadScheduledExecutor(threadFactory);
        this.scheduler.scheduleAtFixedRate(this::onTick, tickMs, tickMs, TimeUnit.MILLISECONDS);

        log.info("心跳时间轮已启动: tickMs={}, timeoutTicks={}, wheelSize={}", tickMs, timeoutTicks, WHEEL_SIZE);
    }

    @PreDestroy
    public void shutdown() {
        running.set(false);
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        buckets.forEach(WheelBucket::clear);
        log.info("心跳时间轮已关闭");
    }

    public void register(Channel channel) {
        if (channel == null || !channel.isActive()) {
            return;
        }

        long expireTick = currentTick.get() + timeoutTicks;
        TimeoutState created = new TimeoutState(channel, expireTick);
        TimeoutState existing = channel.attr(TIMEOUT_STATE).setIfAbsent(created);
        if (existing != null) {
            renewState(existing, expireTick);
            return;
        }

        PortConnectionCounterTemplate.increment(channel);
        trackedConnections.incrementAndGet();
        scheduleState(created, currentTick.get());
        channel.closeFuture().addListener(ignored -> unregister(channel));
    }

    public void renew(Channel channel) {
        if (!running.get() || channel == null || !channel.isActive()) {
            return;
        }

        TimeoutState state = channel.attr(TIMEOUT_STATE).get();
        if (state != null) {
            renewState(state, currentTick.get() + timeoutTicks);
        }
    }

    public void unregister(Channel channel) {
        if (channel == null) {
            return;
        }
        TimeoutState state = channel.attr(TIMEOUT_STATE).getAndSet(null);
        if (state == null) {
            return;
        }
        TimeoutState.DEADLINE_UPDATER.set(state, EXPIRED);
        if (TimeoutState.COUNTED_UPDATER.getAndSet(state, 0) == 1) {
            PortConnectionCounterTemplate.decrement(channel);
            trackedConnections.updateAndGet(value -> Math.max(0L, value - 1L));
        }
    }

    private void renewState(TimeoutState state, long newDeadline) {
        for (;;) {
            long oldDeadline = state.deadlineTick;
            if (oldDeadline == EXPIRED || oldDeadline >= newDeadline) {
                return;
            }
            if (TimeoutState.DEADLINE_UPDATER.compareAndSet(state, oldDeadline, newDeadline)) {
                return;
            }
        }
    }

    private void onTick() {
        if (!running.get()) {
            return;
        }
        try {
            long tick = currentTick.incrementAndGet();
            int slot = (int) (tick & WHEEL_MASK);
            WheelBucket bucket = buckets.get(slot);

            int batch = bucket.size();
            for (int i = 0; i < batch; i++) {
                TimeoutState state = bucket.poll();
                if (state == null) {
                    continue;
                }

                long deadline = state.deadlineTick;
                if (deadline == EXPIRED) {
                    continue;
                }

                if (state.remainingRounds > 0) {
                    state.remainingRounds--;
                    bucket.offer(state);
                    continue;
                }

                if (deadline > tick) {
                    scheduleState(state, tick);
                    continue;
                }

                if (!state.channel.isActive()) {
                    unregister(state.channel);
                    continue;
                }

                // 与 renew 使用同一个 deadline CAS：边界时刻若心跳先续期，超时 CAS 会失败并按新期限重排；
                // 若超时先成功，后续 renew 看到 EXPIRED 不会把已判死连接复活。
                if (TimeoutState.DEADLINE_UPDATER.compareAndSet(state, deadline, EXPIRED)) {
                    fireTimeout(state.channel);
                } else if (state.deadlineTick != EXPIRED) {
                    scheduleState(state, tick);
                }
            }
        } catch (Throwable t) {
            log.error("心跳时间轮执行异常: {}", t.getMessage(), t);
        }
    }

    private void scheduleState(TimeoutState state, long baseTick) {
        long deadline = state.deadlineTick;
        if (deadline == EXPIRED) {
            return;
        }
        long delayTicks = Math.max(1L, deadline - baseTick);
        state.remainingRounds = (delayTicks - 1L) / WHEEL_SIZE;
        int slot = (int) (deadline & WHEEL_MASK);
        buckets.get(slot).offer(state);
    }

    private void fireTimeout(Channel channel) {
        channel.eventLoop().execute(() -> {
            if (channel.isActive()) {
                cleanupHelper.cleanup(channel, "heartbeat_timeout_wheel", true);
            }
        });
    }

    private long resolveTickMs(int heartbeatTimeMs) {
        if (heartbeatTimeMs <= 0) {
            return 1000L;
        }
        long adaptiveTick = heartbeatTimeMs / 8L;
        return Math.max(200L, Math.min(1000L, adaptiveTick));
    }

    public long getTrackedConnections() {
        return trackedConnections.get();
    }

    int getPendingTaskCount() {
        return buckets.stream().mapToInt(WheelBucket::size).sum();
    }

    /**
     * 每条连接仅创建一次，后续心跳只 CAS 更新 deadline，不再创建 TimeoutTask/ChannelId String，
     * 从而把百万连接心跳时的分配速率从 O(心跳数) 降为 O(建连数)。
     */
    private static final class TimeoutState {
        private static final AtomicLongFieldUpdater<TimeoutState> DEADLINE_UPDATER =
                AtomicLongFieldUpdater.newUpdater(TimeoutState.class, "deadlineTick");
        private static final AtomicIntegerFieldUpdater<TimeoutState> COUNTED_UPDATER =
                AtomicIntegerFieldUpdater.newUpdater(TimeoutState.class, "counted");

        private final Channel channel;
        private volatile long deadlineTick;
        @SuppressWarnings("unused")
        private volatile int counted = 1;
        private long remainingRounds;

        private TimeoutState(Channel channel, long expireTick) {
            this.channel = channel;
            this.deadlineTick = expireTick;
        }
    }

    /** ConcurrentLinkedQueue.size() 是 O(n)，单桶十万连接时会白扫一次；单独计数保持 tick 为 O(到期项)。 */
    private static final class WheelBucket {
        private final ConcurrentLinkedQueue<TimeoutState> queue = new ConcurrentLinkedQueue<>();
        private final AtomicInteger size = new AtomicInteger();

        void offer(TimeoutState state) {
            queue.offer(state);
            size.incrementAndGet();
        }

        TimeoutState poll() {
            TimeoutState state = queue.poll();
            if (state != null) {
                size.decrementAndGet();
            }
            return state;
        }

        int size() {
            return size.get();
        }

        void clear() {
            queue.clear();
            size.set(0);
        }
    }
}
