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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
    private static final AttributeKey<Boolean> CLOSE_LISTENER_BOUND =
            AttributeKey.valueOf("im_heartbeat_timeout_wheel_close_listener_bound");

    private final NettyProperties nettyProperties;
    private final ChannelCleanupHelper cleanupHelper;

    private final AtomicLong currentTick = new AtomicLong();
    private final ConcurrentHashMap<String, TimeoutTask> latestTaskMap = new ConcurrentHashMap<>();
    private final Set<String> countedChannels = ConcurrentHashMap.newKeySet();
    private final List<ConcurrentLinkedQueue<TimeoutTask>> buckets = new ArrayList<>(WHEEL_SIZE);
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
                buckets.add(new ConcurrentLinkedQueue<>());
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
        latestTaskMap.clear();
        countedChannels.clear();
        buckets.forEach(ConcurrentLinkedQueue::clear);
        log.info("心跳时间轮已关闭");
    }

    public void register(Channel channel) {
        if (channel == null || !channel.isActive()) {
            return;
        }
        String channelId = channel.id().asLongText();
        if (countedChannels.add(channelId)) {
            PortConnectionCounterTemplate.increment(channel);
        }
        renew(channel);
        bindCloseListener(channel);
    }

    public void renew(Channel channel) {
        if (!running.get() || channel == null || !channel.isActive()) {
            return;
        }

        long expireTick = currentTick.get() + timeoutTicks;
        TimeoutTask task = new TimeoutTask(channel, expireTick);
        latestTaskMap.put(channel.id().asLongText(), task);
        scheduleTask(task, currentTick.get());
    }

    public void unregister(Channel channel) {
        if (channel == null) {
            return;
        }
        String channelId = channel.id().asLongText();
        latestTaskMap.remove(channelId);
        if (countedChannels.remove(channelId)) {
            PortConnectionCounterTemplate.decrement(channel);
        }
    }

    private void bindCloseListener(Channel channel) {
        Boolean bound = channel.attr(CLOSE_LISTENER_BOUND).get();
        if (Boolean.TRUE.equals(bound)) {
            return;
        }
        channel.attr(CLOSE_LISTENER_BOUND).set(Boolean.TRUE);
        channel.closeFuture().addListener(ignored -> unregister(channel));
    }

    private void onTick() {
        if (!running.get()) {
            return;
        }
        try {
            long tick = currentTick.incrementAndGet();
            int slot = (int) (tick & WHEEL_MASK);
            ConcurrentLinkedQueue<TimeoutTask> bucket = buckets.get(slot);

            int batch = bucket.size();
            for (int i = 0; i < batch; i++) {
                TimeoutTask task = bucket.poll();
                if (task == null) {
                    continue;
                }

                String channelId = task.channel.id().asLongText();
                TimeoutTask latest = latestTaskMap.get(channelId);
                if (latest != task) {
                    continue;
                }

                if (task.remainingRounds > 0) {
                    task.remainingRounds--;
                    bucket.offer(task);
                    continue;
                }

                if (task.expireTick > tick) {
                    scheduleTask(task, tick);
                    continue;
                }

                if (!task.channel.isActive()) {
                    unregister(task.channel);
                    continue;
                }

                if (latestTaskMap.remove(channelId, task)) {
                    fireTimeout(task.channel);
                }
            }
        } catch (Throwable t) {
            log.error("心跳时间轮执行异常: {}", t.getMessage(), t);
        }
    }

    private void scheduleTask(TimeoutTask task, long baseTick) {
        long delayTicks = Math.max(1L, task.expireTick - baseTick);
        task.remainingRounds = (delayTicks - 1L) / WHEEL_SIZE;
        int slot = (int) (task.expireTick & WHEEL_MASK);
        buckets.get(slot).offer(task);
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

    private static class TimeoutTask {
        private final Channel channel;
        private final long expireTick;
        private long remainingRounds;

        private TimeoutTask(Channel channel, long expireTick) {
            this.channel = channel;
            this.expireTick = expireTick;
        }
    }
}
