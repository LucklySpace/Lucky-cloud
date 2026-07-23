package com.xy.lucky.connect.nacos;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.count.PortConnectionCounterTemplate;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 将本节点长连接统计发布到 Nacos metadata，im-system 只读取注册中心即可完成聚合。
 */
@Slf4j(topic = LogConstant.Nacos)
@Component
@RequiredArgsConstructor
public class NacosConnectionMetadataPublisher {

    private static final int MIN_INTERVAL_MS = 1000;

    private final NettyProperties nettyProperties;
    private final UserChannelMap userChannelMap;
    private final HeartbeatTimeoutWheel heartbeatTimeoutWheel;
    private final NacosRegistrationService nacosRegistrationService;

    private ScheduledExecutorService scheduler;

    @PostConstruct
    public void start() {
        if (!nettyProperties.isNacosMetadataPublishEnabled()) {
            log.info("Nacos 长连接统计发布已关闭");
            return;
        }
        int intervalMs = Math.max(MIN_INTERVAL_MS, nettyProperties.getNacosMetadataPublishIntervalMs());
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "im-nacos-connection-metadata");
            thread.setDaemon(true);
            return thread;
        };
        scheduler = Executors.newSingleThreadScheduledExecutor(threadFactory);
        scheduler.scheduleWithFixedDelay(this::publishSafely, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
        publishSafely();
        log.info("Nacos 长连接统计发布已启动: intervalMs={}", intervalMs);
    }

    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    void publishSafely() {
        try {
            Map<Integer, Integer> portConnections = snapshotPortConnections();
            int nodeConnections = portConnections.values().stream().mapToInt(Integer::intValue).sum();
            nacosRegistrationService.publishConnectionMetrics(
                    portConnections,
                    nodeConnections,
                    userChannelMap.getOnlineUserCount(),
                    heartbeatTimeoutWheel.getTrackedConnections(),
                    nettyProperties.getMaxConnections());
        } catch (Exception e) {
            log.warn("发布 Nacos 长连接统计异常: {}", e.getMessage(), e);
        }
    }

    private Map<Integer, Integer> snapshotPortConnections() {
        Map<Integer, Integer> snapshot = new HashMap<>();
        PortConnectionCounterTemplate.getAllConnectionCounts()
                .forEach((port, count) -> snapshot.put(port, valueOf(count)));
        return snapshot;
    }

    private int valueOf(AtomicInteger count) {
        return count == null ? 0 : Math.max(0, count.get());
    }
}
