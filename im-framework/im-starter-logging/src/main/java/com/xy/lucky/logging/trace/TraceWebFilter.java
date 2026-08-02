package com.xy.lucky.logging.trace;

import com.xy.lucky.logging.config.LoggingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.concurrent.ThreadLocalRandom;

public class TraceWebFilter implements WebFilter, Ordered {
    private static final Logger log = LoggerFactory.getLogger("request");
    private static final String USER_ID_ATTRIBUTE = "userId";

    private final LoggingProperties props;

    public TraceWebFilter(LoggingProperties props) {
        this.props = props;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String traceId = getOrGenerate(request, props.getTraceHeader());
        String spanId = getOrGenerate(request, props.getSpanHeader());
        String requestId = getOrGenerate(request, props.getRequestHeader());
        String userId = request.getHeaders().getFirst(props.getUserHeader());
        String grayTag = request.getHeaders().getFirst(props.getGrayHeader());
        long start = System.nanoTime();

        ServerHttpRequest mutatedRequest = request.mutate()
                .headers(headers -> {
                    headers.set(props.getTraceHeader(), traceId);
                    headers.set(props.getSpanHeader(), spanId);
                    headers.set(props.getRequestHeader(), requestId);
                })
                .build();
        ServerWebExchange mutatedExchange = exchange.mutate().request(mutatedRequest).build();
        mutatedExchange.getResponse().getHeaders().set(props.getTraceHeader(), traceId);
        mutatedExchange.getResponse().getHeaders().set(props.getSpanHeader(), spanId);
        mutatedExchange.getResponse().getHeaders().set(props.getRequestHeader(), requestId);

        putMdc(traceId, spanId, requestId, userId, grayTag);
        return chain.filter(mutatedExchange)
                .doFinally(signalType -> {
                    String resolvedUserId = (String) mutatedExchange.getAttributes().getOrDefault(USER_ID_ATTRIBUTE, userId);
                    long costMs = (System.nanoTime() - start) / 1_000_000L;
                    Integer status = resolveStatus(mutatedExchange);
                    putMdc(traceId, spanId, requestId, resolvedUserId, grayTag);
                    if (shouldLog(status, costMs)) {
                        log.info("接口请求完成: event=http.request action=complete method={} path={} status={} costMs={} clientIp={} userAgent={} traceId={} spanId={} requestId={} userId={}",
                                request.getMethod(),
                                request.getURI().getRawPath(),
                                status,
                                costMs,
                                resolveClientIp(request),
                                trim(request.getHeaders().getFirst("User-Agent"), props.getMaxUserAgentLength()),
                                traceId,
                                spanId,
                                requestId,
                                resolvedUserId);
                    }
                    clearMdc();
                });
    }

    private String getOrGenerate(ServerHttpRequest request, String headerName) {
        String value = request.getHeaders().getFirst(headerName);
        return StringUtils.hasText(value) ? value : newId();
    }

    private boolean shouldLog(Integer status, long costMs) {
        if (!props.isRequestLogEnabled()) {
            return false;
        }
        if ((status != null && status >= 400) || costMs >= props.getSlowRequestThresholdMs()) {
            return true;
        }
        double sampleRate = normalizeSampleRate(props.getRequestLogSampleRate());
        return sampleRate >= 1D || ThreadLocalRandom.current().nextDouble() < sampleRate;
    }

    private double normalizeSampleRate(double sampleRate) {
        if (Double.isNaN(sampleRate) || sampleRate <= 0D) {
            return 0D;
        }
        return Math.min(sampleRate, 1D);
    }

    private String newId() {
        return Long.toHexString(ThreadLocalRandom.current().nextLong()) + Long.toHexString(System.nanoTime());
    }

    private Integer resolveStatus(ServerWebExchange exchange) {
        HttpStatusCode status = exchange.getResponse().getStatusCode();
        return status == null ? null : status.value();
    }

    private String resolveClientIp(ServerHttpRequest request) {
        String forwardedFor = request.getHeaders().getFirst("X-Forwarded-For");
        if (StringUtils.hasText(forwardedFor)) {
            int comma = forwardedFor.indexOf(',');
            return comma >= 0 ? forwardedFor.substring(0, comma).trim() : forwardedFor.trim();
        }
        String realIp = request.getHeaders().getFirst("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        return request.getRemoteAddress() == null ? null : request.getRemoteAddress().getHostString();
    }

    private void putMdc(String traceId, String spanId, String requestId, String userId, String grayTag) {
        MDC.put(props.getMdcTraceIdKey(), traceId);
        MDC.put(props.getMdcSpanIdKey(), spanId);
        MDC.put(props.getMdcRequestIdKey(), requestId);
        if (StringUtils.hasText(userId)) {
            MDC.put(props.getMdcUserIdKey(), userId);
        }
        if (StringUtils.hasText(grayTag)) {
            MDC.put(props.getMdcGrayKey(), grayTag);
        }
    }

    private void clearMdc() {
        MDC.remove(props.getMdcTraceIdKey());
        MDC.remove(props.getMdcSpanIdKey());
        MDC.remove(props.getMdcRequestIdKey());
        MDC.remove(props.getMdcUserIdKey());
        MDC.remove(props.getMdcGrayKey());
    }

    private String trim(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
