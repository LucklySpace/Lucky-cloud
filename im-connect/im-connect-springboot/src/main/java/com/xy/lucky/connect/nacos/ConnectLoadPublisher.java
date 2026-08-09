package com.xy.lucky.connect.nacos;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.count.PortConnectionCounterTemplate;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 发布 Connect 节点负载的短 TTL 快照。Nacos 只维护拓扑，Redis 承接高频易失的负载数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConnectLoadPublisher {

    private final StringRedisTemplate redisTemplate;
    private final NettyProperties nettyProperties;

    @Value("${brokerId:}")
    private String brokerId;
    @Value("${lucky.im.connect.load-publish-interval-seconds:5}")
    private long publishIntervalSeconds;
    @Value("${lucky.im.connect.load-ttl-seconds:20}")
    private long loadTtlSeconds;

    private ScheduledExecutorService scheduler;

    @PostConstruct
    void start() {
        if (!StringUtils.hasText(brokerId)) {
            log.warn("未配置 brokerId，跳过 Connect 负载快照发布");
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "connect-load-publisher");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::publishSafely, 0,
                Math.max(1L, publishIntervalSeconds), TimeUnit.SECONDS);
    }

    private void publishSafely() {
        try {
            long connections = PortConnectionCounterTemplate.getAllConnectionCounts().values().stream()
                    .mapToLong(counter -> counter.get())
                    .sum();
            long capacity = Math.max(0, nettyProperties.getMaxConnections());
            String value = connections + ":" + capacity;
            redisTemplate.opsForValue().set(
                    NacosMetadataConstants.CONNECT_LOAD_KEY_PREFIX + brokerId,
                    value,
                    Duration.ofSeconds(Math.max(loadTtlSeconds, publishIntervalSeconds * 2)));
        } catch (Exception ex) {
            log.warn("发布 Connect 负载快照失败: brokerId={}, reason={}", brokerId, ex.getMessage());
        }
    }

    @PreDestroy
    void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }
}
