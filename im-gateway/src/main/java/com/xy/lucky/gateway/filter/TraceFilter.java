package com.xy.lucky.gateway.filter;

import com.xy.lucky.logging.config.LoggingProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.ThreadLocalRandom;

@Slf4j(topic = "request")
@RequiredArgsConstructor
public class TraceFilter implements GlobalFilter, Ordered {

    private static final int ORDER = -1000;

    private final LoggingProperties loggingProperties;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String traceId = getOrGenerate(request, loggingProperties.getTraceHeader());
        String spanId = getOrGenerate(request, loggingProperties.getSpanHeader());
        String requestId = getOrGenerate(request, loggingProperties.getRequestHeader());
        long start = System.nanoTime();

        ServerHttpRequest mutatedRequest = request.mutate()
                .headers(headers -> {
                    headers.set(loggingProperties.getTraceHeader(), traceId);
                    headers.set(loggingProperties.getSpanHeader(), spanId);
                    headers.set(loggingProperties.getRequestHeader(), requestId);
                })
                .build();
        ServerWebExchange mutatedExchange = exchange.mutate().request(mutatedRequest).build();
        mutatedExchange.getResponse().getHeaders().set(loggingProperties.getTraceHeader(), traceId);
        mutatedExchange.getResponse().getHeaders().set(loggingProperties.getSpanHeader(), spanId);
        mutatedExchange.getResponse().getHeaders().set(loggingProperties.getRequestHeader(), requestId);

        putMdc(traceId, spanId, requestId, request.getHeaders().getFirst(loggingProperties.getUserHeader()));
        return chain.filter(mutatedExchange)
                .doFinally(signalType -> {
                    String userId = (String) mutatedExchange.getAttributes().getOrDefault(
                            "userId", request.getHeaders().getFirst(loggingProperties.getUserHeader()));
                    long costMs = (System.nanoTime() - start) / 1_000_000L;
                    Integer status = resolveStatus(mutatedExchange);
                    putMdc(traceId, spanId, requestId, userId);
                    if (shouldLog(status, costMs)) {
                        log.info("接口请求完成: method={}, uri={}, status={}, costMs={}, clientIp={}, userAgent={}, traceId={}, spanId={}, requestId={}, userId={}",
                                request.getMethod(),
                                request.getURI().getRawPath(),
                                status,
                                costMs,
                                resolveClientIp(request),
                                trim(request.getHeaders().getFirst("User-Agent"), loggingProperties.getMaxUserAgentLength()),
                                traceId,
                                spanId,
                                requestId,
                                userId);
                    }
                    clearMdc();
                });
    }

    private String getOrGenerate(ServerHttpRequest request, String headerName) {
        String value = request.getHeaders().getFirst(headerName);
        return StringUtils.hasText(value) ? value : newId();
    }

    private void putMdc(String traceId, String spanId, String requestId, String userId) {
        MDC.put("traceId", traceId);
        MDC.put("spanId", spanId);
        MDC.put("requestId", requestId);
        if (StringUtils.hasText(userId)) {
            MDC.put("userId", userId);
        }
    }

    private void clearMdc() {
        MDC.remove("traceId");
        MDC.remove("spanId");
        MDC.remove("requestId");
        MDC.remove("userId");
    }

    private boolean shouldLog(Integer status, long costMs) {
        if (!loggingProperties.isRequestLogEnabled()) {
            return false;
        }
        if ((status != null && status >= 400) || costMs >= loggingProperties.getSlowRequestThresholdMs()) {
            return true;
        }
        double sampleRate = normalizeSampleRate(loggingProperties.getRequestLogSampleRate());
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

    private String trim(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
