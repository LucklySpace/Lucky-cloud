package com.xy.lucky.gateway.config;

import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.List;

/**
 * 网关统一 CORS 策略。CORS 只在边缘层执行；下游服务不再重复写响应头。
 */
@Getter
@ConfigurationProperties(prefix = "lucky.im.gateway.cors")
public class GatewayCorsProperties {

    private List<String> allowedOrigins = List.of("tauri://localhost", "http://tauri.localhost");
    private List<String> allowedMethods = List.of("GET", "POST", "PUT", "DELETE", "OPTIONS");
    private List<String> allowedHeaders = List.of(
            "Authorization", "Content-Type", "X-Requested-With", "X-Nonce", "X-Timestamp");
    private List<String> exposedHeaders = List.of("Content-Disposition", "Content-Type", "Cache-Control");
    private long maxAgeSeconds = 3600L;

    public void setAllowedOrigins(List<String> origins) {
        if (origins == null) {
            throw new IllegalArgumentException("CORS allowed origins must not be null");
        }
        List<String> normalized = origins.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .peek(GatewayCorsProperties::validateExactOrigin)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("At least one exact CORS origin is required");
        }
        this.allowedOrigins = normalized;
    }

    public void setAllowedMethods(List<String> methods) {
        this.allowedMethods = List.copyOf(methods);
    }

    public void setAllowedHeaders(List<String> headers) {
        this.allowedHeaders = List.copyOf(headers);
    }

    public void setExposedHeaders(List<String> headers) {
        this.exposedHeaders = List.copyOf(headers);
    }

    public void setMaxAgeSeconds(long maxAgeSeconds) {
        if (maxAgeSeconds < 0) {
            throw new IllegalArgumentException("CORS max age must not be negative");
        }
        this.maxAgeSeconds = maxAgeSeconds;
    }

    private static void validateExactOrigin(String origin) {
        if (origin.indexOf('*') >= 0) {
            throw new IllegalArgumentException("Wildcard CORS origins are forbidden: " + origin);
        }
        try {
            URI uri = URI.create(origin);
            String path = uri.getPath();
            if (!StringUtils.hasText(uri.getScheme()) || !StringUtils.hasText(uri.getHost())
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || (StringUtils.hasText(path) && !"/".equals(path))) {
                throw new IllegalArgumentException("CORS origin must be scheme://host[:port]: " + origin);
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid exact CORS origin: " + origin, e);
        }
    }
}
