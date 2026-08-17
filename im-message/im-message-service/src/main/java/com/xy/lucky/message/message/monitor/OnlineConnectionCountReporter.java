package com.xy.lucky.message.message.monitor;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.*;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 在线连接数采集上报器。
 *
 * <p>周期性 SCAN 在线用户键，把结果喂给 {@link MessageMetricsRecorder} 的 gauge。
 * 与消息生命周期无关，故独立于编排器：{@code MessageMetricsRecorder} 只负责记录，采集在此。</p>
 *
 * <p>SCAN 是 O(N) 全键空间遍历，键量大时对 Redis 有压力，故默认关闭
 * （{@code lucky.im.message.monitor.connection-count.scan-enabled}）；
 * 关闭时该 bean 不装配，连 Redis 依赖都不会注入。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(
        name = "lucky.im.message.monitor.connection-count.scan-enabled",
        havingValue = "true")
public class OnlineConnectionCountReporter {

    /** SCAN 单批游标大小：过小徒增往返，过大加长单次阻塞。 */
    private static final int SCAN_BATCH_SIZE = 1000;
    /** 刷新间隔下限，避免把 Redis 压垮。 */
    private static final long MIN_REFRESH_INTERVAL_SECONDS = 10L;

    private final RedisTemplate<String, Object> redisTemplate;
    private final MessageMetricsRecorder messageMetricsRecorder;
    private final ScheduledExecutorService scheduledExecutor;

    @Value("${lucky.im.message.monitor.connection-count.refresh-interval-seconds:60}")
    private long refreshIntervalSeconds;

    @Value("${lucky.im.route.read-mode:STRING_ONLY}")
    private RouteReadMode readMode = RouteReadMode.STRING_ONLY;

    private volatile ScheduledFuture<?> refreshTask;

    // 显式构造：项目 lombok.config 未开启 copyableAnnotations，@Qualifier 不会被复制到生成的构造参数上
    public OnlineConnectionCountReporter(
            RedisTemplate<String, Object> redisTemplate,
            MessageMetricsRecorder messageMetricsRecorder,
            @Qualifier("scheduledExecutor") ScheduledExecutorService scheduledExecutor) {
        this.redisTemplate = redisTemplate;
        this.messageMetricsRecorder = messageMetricsRecorder;
        this.scheduledExecutor = scheduledExecutor;
    }

    @PostConstruct
    void start() {
        if (refreshIntervalSeconds <= 0) {
            log.info("在线连接数 SCAN 统计已启用但刷新间隔非正，跳过调度: intervalSeconds={}", refreshIntervalSeconds);
            return;
        }
        long interval = Math.max(MIN_REFRESH_INTERVAL_SECONDS, refreshIntervalSeconds);
        refreshTask = scheduledExecutor.scheduleWithFixedDelay(this::refresh, 0, interval, TimeUnit.SECONDS);
        log.info("在线连接数 SCAN 统计已启用: intervalSeconds={}", interval);
    }

    /** 共享 scheduledExecutor，停机时只取消自己的任务，不关闭线程池。 */
    @PreDestroy
    void stop() {
        ScheduledFuture<?> task = refreshTask;
        if (task != null) {
            task.cancel(false);
        }
    }

    private void refresh() {
        // 读模式感知：读 Hash 时按 N 个 im:route:* 桶累加 HLEN（单次 pipeline，远优于 1e8 键 SCAN）；
        // 否则维持旧 SCAN im:user:* 口径。计数语义一致：每在线用户一条注册（一个 field / 一个 String 键），多端不重复计。
        int count = readMode.readsHash() ? countOnlineConnectionsByHashBuckets() : countOnlineConnectionsByScan();
        messageMetricsRecorder.setOnlineConnectionCount(count);
    }

    /**
     * 累加所有 {@code im:route:{bucket}} 桶的 HLEN。N=BUCKET_COUNT 条 O(1) 命令压进一次 pipeline，60s 一轮成本可忽略。
     */
    private int countOnlineConnectionsByHashBuckets() {
        try {
            @SuppressWarnings({"rawtypes", "unchecked"})
            List<Object> sizes = redisTemplate.executePipelined(new SessionCallback<Object>() {
                @Override
                public Object execute(RedisOperations operations) {
                    HashOperations hashOps = operations.opsForHash();
                    for (int bucket = 0; bucket < RouteKeys.BUCKET_COUNT; bucket++) {
                        hashOps.size(RouteKeys.ROUTE_BUCKET_PREFIX + bucket);
                    }
                    return null;
                }
            });
            long total = 0L;
            if (sizes != null) {
                for (Object size : sizes) {
                    if (size instanceof Number n) {
                        total += n.longValue();
                    }
                }
            }
            return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, total));
        } catch (Exception e) {
            log.warn("按 Hash 桶统计在线连接数失败", e);
            return 0;
        }
    }

    private int countOnlineConnectionsByScan() {
        String pattern = IMConstant.USER_CACHE_PREFIX + "*";
        Integer count = redisTemplate.execute((RedisCallback<Integer>) connection -> {
            int total = 0;
            ScanOptions options = ScanOptions.scanOptions()
                    .match(pattern)
                    .count(SCAN_BATCH_SIZE)
                    .build();
            try (Cursor<byte[]> cursor = connection.keyCommands().scan(options)) {
                while (cursor.hasNext()) {
                    cursor.next();
                    total++;
                }
            } catch (Exception e) {
                log.warn("统计在线连接数失败", e);
            }
            return total;
        });
        return count == null ? 0 : Math.max(0, count);
    }
}
