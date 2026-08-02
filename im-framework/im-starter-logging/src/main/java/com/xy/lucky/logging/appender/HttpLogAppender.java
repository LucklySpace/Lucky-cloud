package com.xy.lucky.logging.appender;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.UnsynchronizedAppenderBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.logging.config.LoggingProperties;
import com.xy.lucky.logging.sender.AsyncLogSender;
import org.slf4j.MDC;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;

/**
 * 简练版 HttpLogAppender
 * 仅支持 Spring Boot 自动配置，不再支持 logback-plus.xml 配置属性
 */
public class HttpLogAppender extends UnsynchronizedAppenderBase<ILoggingEvent> {
    private LoggingProperties props;
    private AsyncLogSender sender;
    private String resolvedAddress;

    // XML 配置支持的可选属性（通过setter注入）
    private String serverBaseUrl;
    private String apiKey;
    private String url;
    private String ingestPath;
    private String ingestBatchPath;
    private String module;
    private String service;
    private Integer queueCapacity;
    private Integer batchSize;
    private Long flushIntervalMs;
    private Long connectTimeoutMs;
    private Long readTimeoutMs;
    private Boolean gzipEnabled;
    private Boolean includeThread;
    private String address;
    private String mdcTraceIdKey;
    private String mdcSpanIdKey;
    private String mdcRequestIdKey;
    private String mdcUserIdKey;
    private Boolean enabled;
    private String env;

    public HttpLogAppender() {
    }

    public HttpLogAppender(LoggingProperties props, AsyncLogSender sender) {
        this.props = props;
        this.sender = sender;
    }

    @Override
    public void start() {
        if (this.props == null) {
            LoggingProperties p = new LoggingProperties();
            if (enabled != null) p.setEnabled(enabled);
            if (url != null) p.setServerBaseUrl(url);
            if (serverBaseUrl != null) p.setServerBaseUrl(serverBaseUrl);
            if (apiKey != null) p.setApiKey(apiKey);
            if (ingestPath != null) p.setIngestPath(ingestPath);
            if (ingestBatchPath != null) p.setIngestBatchPath(ingestBatchPath);
            String appName = module;
            if (appName == null || appName.isBlank()) {
                appName = System.getProperty("spring.application.name");
            }
            if (appName == null || appName.isBlank()) {
                appName = System.getenv("SPRING_APPLICATION_NAME");
            }
            if (appName != null && !appName.isBlank()) {
                p.setModule(appName);
            } else if (module != null) {
                p.setModule(module);
            }
            if (service != null) p.setService(service);
            if (queueCapacity != null && queueCapacity > 0) p.setQueueCapacity(queueCapacity);
            if (batchSize != null && batchSize > 0) p.setBatchSize(batchSize);
            if (flushIntervalMs != null && flushIntervalMs > 0) p.setFlushIntervalMs(flushIntervalMs);
            if (connectTimeoutMs != null && connectTimeoutMs > 0) p.setConnectTimeoutMs(connectTimeoutMs);
            if (readTimeoutMs != null && readTimeoutMs > 0) p.setReadTimeoutMs(readTimeoutMs);
            if (gzipEnabled != null) p.setGzipEnabled(gzipEnabled);
            if (includeThread != null) p.setIncludeThread(includeThread);
            if (address != null) p.setAddress(address);
            if (mdcTraceIdKey != null) p.setMdcTraceIdKey(mdcTraceIdKey);
            if (mdcSpanIdKey != null) p.setMdcSpanIdKey(mdcSpanIdKey);
            if (mdcRequestIdKey != null) p.setMdcRequestIdKey(mdcRequestIdKey);
            if (mdcUserIdKey != null) p.setMdcUserIdKey(mdcUserIdKey);
            if (env != null) p.setEnv(env);
            this.props = p;
        }
        if (this.props.getService() == null || this.props.getService().isBlank()) {
            this.props.setService(this.props.getModule());
        }
        if (this.sender == null) {
            this.sender = new AsyncLogSender(this.props, new ObjectMapper());
            if (this.props.isEnabled()) {
                this.sender.start();
            }
        }
        super.start();
    }

    @Override
    public void stop() {
        try {
            if (this.sender != null) {
                this.sender.stop();
            }
        } finally {
            super.stop();
        }
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (!props.isEnabled()) return;
        sender.offer(toRecord(event));
    }

    private Map<String, Object> toRecord(ILoggingEvent event) {
        Map<String, Object> map = new HashMap<>();
        map.put("level", event.getLevel().toString());
        map.put("module", resolve(module, props.getModule()));
        map.put("service", resolve(service, props.getService()));
        map.put("env", resolve(env, props.getEnv()));
        map.put("address", resolveAddress());
        map.put("message", event.getFormattedMessage());
        map.put("logger", event.getLoggerName());
        // 发 epoch 毫秒(绝对时刻,无时区歧义);服务端 LenientTimeJacksonConfig 统一按服务端时区归一化为 LocalDateTime。
        map.put("timestamp", event.getTimeStamp());

        if (props.isIncludeThread()) {
            map.put("thread", event.getThreadName());
        }

        String traceId = MDC.get(props.getMdcTraceIdKey());
        if (traceId != null) map.put("traceId", traceId);

        String spanId = MDC.get(props.getMdcSpanIdKey());
        if (spanId != null) map.put("spanId", spanId);

        String requestId = MDC.get(props.getMdcRequestIdKey());
        if (requestId != null) map.put("requestId", requestId);

        String userId = MDC.get(props.getMdcUserIdKey());
        if (userId != null) map.put("userId", userId);

        IThrowableProxy tp = event.getThrowableProxy();
        if (tp != null) {
            map.put("exception", ThrowableProxyUtil.asString(tp));
        }
        return map;
    }

    private String resolve(String preferred, String fallback) {
        return preferred != null && !preferred.isBlank() ? preferred : fallback;
    }

    private String resolveAddress() {
        if (resolvedAddress != null) return resolvedAddress;
        if (props.getAddress() != null) {
            return resolvedAddress = props.getAddress();
        }
        try {
            return resolvedAddress = InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            return resolvedAddress = "unknown";
        }
    }


    // setters for XML configuration
    public void setServerBaseUrl(String serverBaseUrl) {
        this.serverBaseUrl = serverBaseUrl;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public void setIngestPath(String ingestPath) {
        this.ingestPath = ingestPath;
    }

    public void setIngestBatchPath(String ingestBatchPath) {
        this.ingestBatchPath = ingestBatchPath;
    }

    public void setModule(String module) {
        this.module = module;
    }

    public void setService(String service) {
        this.service = service;
    }

    public void setQueueCapacity(Integer queueCapacity) {
        this.queueCapacity = queueCapacity;
    }

    public void setBatchSize(Integer batchSize) {
        this.batchSize = batchSize;
    }

    public void setFlushIntervalMs(Long flushIntervalMs) {
        this.flushIntervalMs = flushIntervalMs;
    }

    public void setConnectTimeoutMs(Long connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public void setReadTimeoutMs(Long readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public void setGzipEnabled(Boolean gzipEnabled) {
        this.gzipEnabled = gzipEnabled;
    }

    public void setIncludeThread(Boolean includeThread) {
        this.includeThread = includeThread;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public void setMdcTraceIdKey(String mdcTraceIdKey) {
        this.mdcTraceIdKey = mdcTraceIdKey;
    }

    public void setMdcSpanIdKey(String mdcSpanIdKey) {
        this.mdcSpanIdKey = mdcSpanIdKey;
    }

    public void setMdcRequestIdKey(String mdcRequestIdKey) {
        this.mdcRequestIdKey = mdcRequestIdKey;
    }

    public void setMdcUserIdKey(String mdcUserIdKey) {
        this.mdcUserIdKey = mdcUserIdKey;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public void setEnv(String env) {
        this.env = env;
    }
}
