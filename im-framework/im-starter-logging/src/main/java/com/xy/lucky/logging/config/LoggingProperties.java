package com.xy.lucky.logging.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 日志上报配置
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.logging")
public class LoggingProperties {
    private boolean enabled = true;
    private String serverBaseUrl = "http://localhost:8200";
    /** im-logging 采集接口鉴权密钥；为空时不发送。 */
    private String apiKey;
    private String ingestPath = "/api/logs";
    private String ingestBatchPath = "/api/logs/batch";
    private String module;
    private String service;
    private String env;
    private boolean attachToRootLogger = false;
    private int queueCapacity = 8192;
    private int batchSize = 200;
    private long flushIntervalMs = 500;
    private long connectTimeoutMs = 2000;
    private long readTimeoutMs = 3000;
    /** 并发在途请求上限:im-logging 慢时对发送线程回压(不阻塞业务),超出即由队列丢弃兜底。 */
    private int maxInFlight = 4;
    private boolean gzipEnabled = true;
    private boolean includeThread = true;
    private String address;
    private String traceHeader = "X-Trace-Id";
    private String spanHeader = "X-Span-Id";
    private String requestHeader = "X-Request-Id";
    private String userHeader = "X-User-Id";
    // 灰度/金丝雀标签：网关据规则命中后注入下游头 X-Gray-Tag，各服务入站读入 MDC grayTag，
    // 再由 im-starter-dubbo 的 TraceContextFilter 随 RPC 透传，GrayTagRoutingFilter 据此做标签路由。
    private String grayHeader = "X-Gray-Tag";
    private String mdcTraceIdKey = "traceId";
    private String mdcSpanIdKey = "spanId";
    private String mdcRequestIdKey = "requestId";
    private String mdcUserIdKey = "userId";
    private String mdcGrayKey = "grayTag";
    private boolean requestLogEnabled = true;
    private double requestLogSampleRate = 0.01D;
    private long slowRequestThresholdMs = 1000L;
    private int maxUserAgentLength = 160;
}
