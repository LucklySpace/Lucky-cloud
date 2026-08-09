package com.xy.lucky.auth.service.impl;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 将可信边缘代理写入的国家码解析为连接区域。
 *
 * <p>客户端不提交 Region，避免版本发布与机房拓扑耦合。生产环境的源站必须仅允许可信代理访问，
 * 并由代理覆盖 {@code CF-IPCountry}，否则该请求头可以被直连客户端伪造。区域仅用于路由优化，
 * 不参与认证或数据权限判断。</p>
 */
@Component
public class ConnectRegionResolver {

    private final String defaultRegion;
    private final Map<String, String> countryRegionMap;

    public ConnectRegionResolver(
            @Value("${auth.connect-routing.default-region:local}") String defaultRegion,
            @Value("${auth.connect-routing.country-region-map:}") String mappings) {
        this.defaultRegion = StringUtils.hasText(defaultRegion) ? defaultRegion.trim() : "local";
        this.countryRegionMap = parseMappings(mappings);
    }

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return defaultRegion;
        }
        String country = request.getHeader("CF-IPCountry");
        if (!StringUtils.hasText(country)) {
            return defaultRegion;
        }
        return countryRegionMap.getOrDefault(country.trim().toUpperCase(Locale.ROOT), defaultRegion);
    }

    private static Map<String, String> parseMappings(String mappings) {
        if (!StringUtils.hasText(mappings)) {
            return Map.of();
        }
        return Arrays.stream(mappings.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(entry -> entry.split("=", 2))
                .filter(parts -> parts.length == 2
                        && StringUtils.hasText(parts[0])
                        && StringUtils.hasText(parts[1]))
                .collect(Collectors.toUnmodifiableMap(
                        parts -> parts[0].trim().toUpperCase(Locale.ROOT),
                        parts -> parts[1].trim(),
                        (first, ignored) -> first));
    }
}
