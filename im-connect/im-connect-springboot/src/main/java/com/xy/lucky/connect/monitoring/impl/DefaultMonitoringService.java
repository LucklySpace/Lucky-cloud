package com.xy.lucky.connect.monitoring.impl;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.monitoring.MonitoringService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存级监控服务默认实现。
 */
@Slf4j(topic = LogConstant.Monitoring)
@Component
public class DefaultMonitoringService implements MonitoringService {

    private final Map<String, AtomicLong> counters = new ConcurrentHashMap<>();

    @Override
    public void reportCritical(String context, Exception ex) {
        log.error("[严重异常] 来源: {}, 类型: {}, 消息: {}", context, ex.getClass().getSimpleName(), ex.getMessage(), ex);
        incrementCounter("exception.critical", "context:" + context, "type:" + ex.getClass().getSimpleName());
    }

    @Override
    public void reportError(String context, Exception ex) {
        log.error("[错误] 来源: {}, 类型: {}, 消息: {}", context, ex.getClass().getSimpleName(), ex.getMessage(), ex);
        incrementCounter("exception.error", "context:" + context, "type:" + ex.getClass().getSimpleName());
    }

    @Override
    public void reportWarning(String context, String message, Exception ex) {
        log.warn("[警告] 来源: {}, 消息: {}, 异常: {}", context, message, ex == null ? null : ex.getMessage(), ex);
        incrementCounter("exception.warning", "context:" + context);
    }

    @Override
    public void recordMetric(String name, double value, String... tags) {
        log.debug("记录指标: {} = {}", formatMetricKey(name, tags), value);
    }

    @Override
    public void incrementCounter(String name, String... tags) {
        String key = formatMetricKey(name, tags);
        counters.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
        log.debug("计数器增加: {}", key);
    }

    @Override
    public void recordTime(String name, long timeInMs, String... tags) {
        log.debug("记录耗时: {} = {}ms", formatMetricKey(name, tags), timeInMs);
    }

    public long getCounterValue(String name, String... tags) {
        AtomicLong counter = counters.get(formatMetricKey(name, tags));
        return counter == null ? 0L : counter.get();
    }

    private String formatMetricKey(String name, String... tags) {
        if (tags == null || tags.length == 0) {
            return name;
        }
        return name + ":" + String.join(",", Arrays.asList(tags));
    }
}
