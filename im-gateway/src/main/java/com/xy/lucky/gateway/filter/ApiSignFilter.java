package com.xy.lucky.gateway.filter;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.utils.ResponseUtil;
import com.xy.lucky.gateway.utils.SignUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class ApiSignFilter implements GlobalFilter, Ordered {

    private static final int ORDER = -180;

    private final GatewayAuthProperties properties;
    private final ReactiveStringRedisTemplate reactiveStringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        GatewayAuthProperties.ApiSign config = properties.getSign();
        if (!properties.isEnabled() || !config.isEnabled()) {
            return chain.filter(exchange);
        }

        ServerHttpRequest request = exchange.getRequest();
        if (HttpMethod.GET.equals(request.getMethod()) || HttpMethod.HEAD.equals(request.getMethod())) {
            return validateSignature(exchange, "")
                    .flatMap(valid -> Boolean.TRUE.equals(valid)
                            ? chain.filter(exchange)
                            : ResponseUtil.writeJson(exchange, HttpStatus.BAD_REQUEST, "SIGNATURE_INVALID"));
        }

        int maxBodyBytes = Math.max(1, config.getMaxBodyBytes());
        if (request.getHeaders().getContentLength() > maxBodyBytes) {
            return ResponseUtil.writeJson(exchange, HttpStatus.PAYLOAD_TOO_LARGE, "SIGNED_BODY_TOO_LARGE");
        }
        return DataBufferUtils.join(request.getBody(), maxBodyBytes)
                .defaultIfEmpty(exchange.getResponse().bufferFactory().wrap(new byte[0]))
                .flatMap(dataBuffer -> {
                    byte[] bodyBytes = new byte[dataBuffer.readableByteCount()];
                    dataBuffer.read(bodyBytes);
                    DataBufferUtils.release(dataBuffer);
                    String bodyString = new String(bodyBytes, StandardCharsets.UTF_8);
                    return validateSignature(exchange, bodyString)
                            .flatMap(valid -> {
                                if (Boolean.FALSE.equals(valid)) {
                                    return ResponseUtil.writeJson(exchange, HttpStatus.BAD_REQUEST, "SIGNATURE_INVALID");
                                }
                                ServerHttpRequest mutatedRequest = new ServerHttpRequestDecorator(request) {
                                    @Override
                                    public Flux<DataBuffer> getBody() {
                                        return Flux.just(exchange.getResponse().bufferFactory().wrap(bodyBytes));
                                    }
                                };
                                return chain.filter(exchange.mutate().request(mutatedRequest).build());
                            });
                })
                .onErrorResume(DataBufferLimitException.class,
                        error -> ResponseUtil.writeJson(exchange, HttpStatus.PAYLOAD_TOO_LARGE,
                                "SIGNED_BODY_TOO_LARGE"));
    }

    private Mono<Boolean> validateSignature(ServerWebExchange exchange, String body) {
        ServerHttpRequest request = exchange.getRequest();
        Map<String, String> queryParams = request.getQueryParams().toSingleValueMap();
        Map<String, Object> allParams = new HashMap<>();
        if (!CollectionUtils.isEmpty(queryParams)) {
            allParams.putAll(queryParams);
        }
        if (StringUtils.hasText(body) && isJsonRequest(request)) {
            try {
                Map<?, ?> jsonMap = objectMapper.readValue(body, Map.class);
                if (jsonMap != null) {
                    if (containsComplexValue(jsonMap)) {
                        log.warn("签名请求包含复杂 JSON 字段: event=gateway.sign action=validate status=failed path={} reason=complex_json_body",
                                request.getURI().getPath());
                        return Mono.just(false);
                    }
                    jsonMap.forEach((k, v) -> allParams.put(String.valueOf(k), v));
                }
            } catch (Exception e) {
                log.warn("签名解析 JSON Body 失败: event=gateway.sign action=parse-body status=degraded path={} reason={}",
                        request.getURI().getPath(), e.getMessage());
            }
        }

        String appId = valueOf(allParams.get("appId"));
        String sign = valueOf(allParams.get("sign"));
        String nonce = valueOf(allParams.get("nonce"));
        String timestampStr = valueOf(allParams.get("timestamp"));
        if (!StringUtils.hasText(appId) || !StringUtils.hasText(sign)
                || !StringUtils.hasText(nonce) || !StringUtils.hasText(timestampStr)) {
            return Mono.just(false);
        }

        long now = System.currentTimeMillis() / 1000L;
        long ts = parseLong(timestampStr);
        if (Math.abs(now - ts) > properties.getSign().getExpireTimeSeconds()) {
            log.warn("签名时间戳超时: event=gateway.sign action=validate status=failed appId={} timestamp={} expireSeconds={}",
                    appId, timestampStr, properties.getSign().getExpireTimeSeconds());
            return Mono.just(false);
        }

        String nonceKey = "gw:sign:nonce:" + appId + ":" + nonce;
        return getSecret(appId).flatMap(secret -> {
            if (!StringUtils.hasText(secret)) {
                return Mono.just(false);
            }
            String calculated = SignUtils.calculateSign(allParams, secret);
            boolean signatureValid = MessageDigest.isEqual(
                    sign.toUpperCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                    calculated.toUpperCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
            if (!signatureValid) {
                return Mono.just(false);
            }
            return reactiveStringRedisTemplate.opsForValue()
                    .setIfAbsent(nonceKey, "1", Duration.ofSeconds(properties.getSign().getExpireTimeSeconds()))
                    .map(saved -> {
                        if (Boolean.FALSE.equals(saved)) {
                            log.warn("签名 Nonce 重放: event=gateway.sign action=validate status=failed appId={} nonce={}",
                                    appId, nonce);
                            return false;
                        }
                        return true;
                    });
        });
    }

    private Mono<String> getSecret(String appId) {
        String key = properties.getSign().getSecretKeyPrefix() + appId;
        return reactiveStringRedisTemplate.opsForValue().get(key).defaultIfEmpty("");
    }

    private boolean isJsonRequest(ServerHttpRequest request) {
        MediaType contentType = request.getHeaders().getContentType();
        return contentType != null && MediaType.APPLICATION_JSON.isCompatibleWith(contentType);
    }

    private boolean containsComplexValue(Map<?, ?> values) {
        return values.values().stream().anyMatch(value -> value instanceof Map<?, ?>
                || value instanceof Iterable<?> || (value != null && value.getClass().isArray()));
    }

    private long parseLong(String val) {
        try {
            return Long.parseLong(val);
        } catch (Exception e) {
            return 0;
        }
    }

    private String valueOf(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
