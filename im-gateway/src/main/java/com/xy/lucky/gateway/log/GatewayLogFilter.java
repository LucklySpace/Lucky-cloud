package com.xy.lucky.gateway.log;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.utils.IPAddressUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayLogFilter implements GlobalFilter, Ordered {

    private static final String START_TIME_ATTR = "startTime";
    private static final int ORDER = 900;

    private final GatewayAuthProperties properties;

    /** 访问日志总开关；关闭后连计时都省。 */
    @Value("${lucky.im.gateway.access-log.enabled:true}")
    private boolean accessLogEnabled = true;

    /** 访问日志采样率 [0,1]：默认 1.0 全量（行为不变）。高 RPS/连接风暴下调小（如 0.01）以降日志 I/O 与 IP 解析开销。 */
    @Value("${lucky.im.gateway.access-log.sample-rate:1.0}")
    private double accessLogSampleRate = 1.0;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!accessLogEnabled) {
            return chain.filter(exchange);
        }
        exchange.getAttributes().put(START_TIME_ATTR, System.currentTimeMillis());
        return chain.filter(exchange).then(Mono.fromRunnable(() -> logAccess(exchange)));
    }

    private void logAccess(ServerWebExchange exchange) {
        // 采样未命中：跳过，连 IP 解析都不做（IP 解析是本过滤器的主要热路径开销）
        if (accessLogSampleRate < 1.0
                && ThreadLocalRandom.current().nextDouble() >= accessLogSampleRate) {
            return;
        }
        Long startTime = exchange.getAttribute(START_TIME_ATTR);
        long duration = (startTime != null) ? (System.currentTimeMillis() - startTime) : -1;

        ServerHttpRequest request = exchange.getRequest();
        ServerHttpResponse response = exchange.getResponse();

        String ip = IPAddressUtil.getIPAddress(request, properties.getIpGuard().getTrustedProxies());
        String method = request.getMethod().toString();
        String path = request.getPath().value();
        int status = response.getStatusCode() != null ? response.getStatusCode().value() : 0;

        log.info("网关访问完成: event=gateway.access action=route method={} path={} status={} costMs={} clientIp={}",
                method, path, status, duration, ip);

        if (log.isDebugEnabled()) {
            URI originalUri = getOriginalUri(exchange);
            log.debug("网关路由明细: event=gateway.route action=forward method={} path={} target={} queryParamCount={}",
                    method, path, originalUri, request.getQueryParams().size());
        }
    }

    private URI getOriginalUri(ServerWebExchange exchange) {
        LinkedHashSet<URI> uris = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ORIGINAL_REQUEST_URL_ATTR);
        return (uris != null && !uris.isEmpty()) ? uris.iterator().next() : exchange.getRequest().getURI();
    }
}
