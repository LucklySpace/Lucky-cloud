package com.xy.lucky.connect.monitoring;

/**
 * 监控服务接口。
 */
public interface MonitoringService {

    void reportCritical(String context, Exception ex);

    void reportError(String context, Exception ex);

    void reportWarning(String context, String message, Exception ex);

    void recordMetric(String name, double value, String... tags);

    void incrementCounter(String name, String... tags);

    void recordTime(String name, long timeInMs, String... tags);
}
