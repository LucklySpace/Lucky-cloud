package com.xy.lucky.gateway.filter;

import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.gateway.auth.TokenAuthCache;
import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.utils.ResponseUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayAuthFilter implements GlobalFilter, Ordered {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final int ORDER = -150;

    private final GatewayAuthProperties properties;
    private final ReactiveStringRedisTemplate reactiveStringRedisTemplate;
    private final TokenAuthCache tokenAuthCache;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        GatewayAuthProperties.Auth config = properties.getAuth();
        if (!properties.isEnabled() || !config.isEnabled()) {
            return chain.filter(exchange);
        }

        String path = exchange.getRequest().getPath().value();
        if (isIgnored(path) || isDelegated(path, config) || isSwaggerRequest(path)) {
            return chain.filter(exchange);
        }

        if (isSwaggerTryoutRequest(exchange.getRequest(), config)) {
            return chain.filter(mutatedSwaggerTryoutExchange(exchange, config));
        }

        String token = resolveToken(exchange.getRequest());
        if (!StringUtils.hasText(token)) {
            return ResponseUtil.writeJson(exchange, HttpStatus.UNAUTHORIZED, "MISSING_TOKEN");
        }

        // 进程内鉴权缓存命中：短 TTL 内跳过验签 + 黑名单 + 版本校验，直接放行（防重放 nonce 仍每请求校验）。
        String cachedUserId = tokenAuthCache.hitUserId(token);
        if (cachedUserId != null) {
            return authenticatedForward(exchange, chain, config, cachedUserId);
        }

        if (!JwtUtil.validateAccessToken(token)) {
            return ResponseUtil.writeJson(exchange, HttpStatus.UNAUTHORIZED, "INVALID_TOKEN");
        }

        String userId = JwtUtil.getUsername(token);
        if (!StringUtils.hasText(userId)) {
            return ResponseUtil.writeJson(exchange, HttpStatus.UNAUTHORIZED, "INVALID_TOKEN_USER");
        }

        // 撤销校验：键格式与 im-auth 写入口径共用 core 的 AuthTokenKeys（前缀 im:auth:token:blacklist: + sha256(token)）。
        // 曾因两侧各自硬编码前缀(auth: vs im:auth:)+是否哈希不一致，网关命中空键空间→登出/撤销在网关不生效。
        Mono<Boolean> blacklistCheck = config.isCheckBlacklistEnabled()
                ? reactiveStringRedisTemplate.hasKey(com.xy.lucky.core.utils.AuthTokenKeys.blacklistKey(token))
                : Mono.just(false);

        return blacklistCheck.flatMap(blacklisted -> {
            if (Boolean.TRUE.equals(blacklisted)) {
                return ResponseUtil.writeJson(exchange, HttpStatus.UNAUTHORIZED, "TOKEN_REVOKED");
            }
            return checkTokenVersion(config, token, userId).flatMap(versionValid -> {
                if (!Boolean.TRUE.equals(versionValid)) {
                    return ResponseUtil.writeJson(exchange, HttpStatus.UNAUTHORIZED, "TOKEN_VERSION_INVALID");
                }
                // 完整校验通过 → 缓存正结果，供 TTL 窗口内后续请求命中（条目受令牌真实 exp 约束）。
                tokenAuthCache.store(token, userId, System.currentTimeMillis() + JwtUtil.getRemainingMillis(token));
                return authenticatedForward(exchange, chain, config, userId);
            });
        }).onErrorResume(ex -> {
            log.error("网关认证异常: event=gateway.auth action=authenticate status=failed path={} reason={}",
                    path, ex.getMessage(), ex);
            return ResponseUtil.writeJson(exchange, HttpStatus.INTERNAL_SERVER_ERROR, "AUTH_SYSTEM_ERROR");
        });
    }

    /**
     * 鉴权通过后的统一放行：注入 X-User-Id、执行防重放校验、透传下游。缓存命中与完整校验两条路径共用，
     * 保证注入的下游身份头与防重放语义完全一致。
     */
    private Mono<Void> authenticatedForward(ServerWebExchange exchange, GatewayFilterChain chain,
                                            GatewayAuthProperties.Auth config, String userId) {
        exchange.getAttributes().put("userId", userId);
        return enforceReplayProtection(exchange, userId)
                .flatMap(allowed -> Boolean.TRUE.equals(allowed) ? Mono.defer(() -> {
                    ServerHttpRequest mutated = exchange.getRequest().mutate()
                            .headers(headers -> headers.set(config.getUserHeader(), userId))
                            .build();
                    return chain.filter(exchange.mutate().request(mutated).build());
                }) : Mono.empty());
    }

    /**
     * 令牌版本校验：与 im-auth 的 {@code TokenVersionService.isVersionValid} 同口径，把「按版本批量失效」
     * （改密码 / 强制全端登出 = {@code incrementVersion}）落到网关这个强制点。下游服务信任网关注入的
     * X-User-Id，故版本校验必须在此做，否则版本落后的旧令牌会一直通行到自然过期（access 默认 30 分钟）。
     *
     * <p>Redis 权威版本键经 core {@link com.xy.lucky.core.utils.AuthTokenKeys#versionKey} 与 im-auth 写入口径
     * 共用，避免像黑名单那样两侧各自硬编码前缀导致漂移。键缺失/非数字按版本 0 处理（= 从未失效过，
     * 老部署平滑兼容）；令牌 {@code ver} < 当前版本即属于某次失效之前的签发，拒绝。
     *
     * <p>与黑名单一致：按请求实时读 Redis。为削减高频热路径的读放大，鉴权正结果由 {@link TokenAuthCache}
     * 做短 TTL 进程内缓存（默认 10s）——命中即整体跳过验签/黑名单/版本，代价是撤销延迟一个 TTL 生效
     * （有上限、可 {@code token-cache-enabled=false} 关闭恢复即时失效）。未命中时本校验仍实时读 Redis。
     */
    private Mono<Boolean> checkTokenVersion(GatewayAuthProperties.Auth config, String token, String userId) {
        if (!config.isCheckTokenVersionEnabled()) {
            return Mono.just(true);
        }
        long tokenVersion = JwtUtil.getTokenVersion(token);
        return reactiveStringRedisTemplate.opsForValue()
                .get(com.xy.lucky.core.utils.AuthTokenKeys.versionKey(userId))
                .map(GatewayAuthFilter::parseVersion)
                .defaultIfEmpty(0L)
                .map(currentVersion -> tokenVersion >= currentVersion);
    }

    private static long parseVersion(String raw) {
        if (!StringUtils.hasText(raw)) {
            return 0L;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private Mono<Boolean> enforceReplayProtection(ServerWebExchange exchange, String userId) {
        GatewayAuthProperties.Auth config = properties.getAuth();
        if (!config.isReplayProtectionEnabled()) {
            return Mono.just(true);
        }

        String method = exchange.getRequest().getMethod().name();
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            return Mono.just(true);
        }

        String nonce = exchange.getRequest().getHeaders().getFirst(config.getNonceHeader());
        String timestampValue = exchange.getRequest().getHeaders().getFirst(config.getTimestampHeader());
        if (!StringUtils.hasText(nonce) || !StringUtils.hasText(timestampValue)) {
            return ResponseUtil.writeJson(exchange, HttpStatus.BAD_REQUEST, "MISSING_NONCE_TIMESTAMP").thenReturn(false);
        }

        long timestamp = parseTimestamp(timestampValue);
        long nowSeconds = System.currentTimeMillis() / 1000L;
        if (timestamp < 0 || Math.abs(nowSeconds - timestamp) > config.getTimestampWindowSeconds()) {
            return ResponseUtil.writeJson(exchange, HttpStatus.BAD_REQUEST, "TIMESTAMP_OUT_OF_RANGE").thenReturn(false);
        }

        String nonceKey = "gw:auth:nonce:" + userId + ":" + nonce;
        return reactiveStringRedisTemplate.opsForValue()
                .setIfAbsent(nonceKey, "1", Duration.ofSeconds(config.getNonceTtlSeconds()))
                .flatMap(saved -> Boolean.TRUE.equals(saved)
                        ? Mono.just(true)
                        : ResponseUtil.writeJson(exchange, HttpStatus.BAD_REQUEST, "REPLAY_ATTACK_DETECTED").thenReturn(false));
    }

    private long parseTimestamp(String value) {
        try {
            long ts = Long.parseLong(value);
            return ts > 1000000000000L ? ts / 1000L : ts;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String resolveToken(ServerHttpRequest request) {
        GatewayAuthProperties.Auth config = properties.getAuth();
        String header = request.getHeaders().getFirst(config.getHeader());
        if (StringUtils.hasText(header)) {
            return stripBearer(header);
        }
        // 不从 URL 查询参数读取 token：访问日志、代理和浏览器历史会持久化完整 URL，导致令牌泄露。
        return null;
    }

    private String stripBearer(String token) {
        GatewayAuthProperties.Auth config = properties.getAuth();
        String prefix = config.getBearerPrefix();
        if (StringUtils.hasText(prefix) && token.startsWith(prefix)) {
            return token.substring(prefix.length()).trim();
        }
        return token.trim();
    }

    private boolean isIgnored(String path) {
        return properties.getIgnore().stream().anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    private boolean isDelegated(String path, GatewayAuthProperties.Auth config) {
        return config.getDelegatedPaths().stream().anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    private boolean isSwaggerRequest(String path) {
        return "/doc.html".equals(path)
                || "/swagger-ui.html".equals(path)
                || PATH_MATCHER.match("/swagger-ui/**", path)
                || PATH_MATCHER.match("/webjars/**", path)
                || PATH_MATCHER.match("/swagger-resources/**", path)
                || "/v3/api-docs".equals(path)
                || PATH_MATCHER.match("/v3/api-docs/**", path)
                || PATH_MATCHER.match("/*/v3/api-docs", path)
                || PATH_MATCHER.match("/*/v3/api-docs/**", path);
    }

    private boolean isSwaggerTryoutRequest(ServerHttpRequest request, GatewayAuthProperties.Auth config) {
        if (!config.isSwaggerTryoutBypassEnabled()) {
            return false;
        }
        String path = request.getPath().value();
        if (isSwaggerRequest(path)) {
            return false;
        }
        String referer = request.getHeaders().getFirst(HttpHeaders.REFERER);
        if (!StringUtils.hasText(referer)) {
            return false;
        }
        String refererPath;
        try {
            refererPath = UriComponentsBuilder.fromUriString(referer).build().getPath();
        } catch (IllegalArgumentException ex) {
            return false;
        }
        return "/doc.html".equals(refererPath)
                || "/swagger-ui.html".equals(refererPath)
                || PATH_MATCHER.match("/swagger-ui/**", refererPath);
    }

    private ServerWebExchange mutatedSwaggerTryoutExchange(ServerWebExchange exchange, GatewayAuthProperties.Auth config) {
        if (!StringUtils.hasText(config.getSwaggerTryoutUserId())) {
            return exchange;
        }
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> headers.set(config.getUserHeader(), config.getSwaggerTryoutUserId()))
                .build();
        return exchange.mutate().request(mutated).build();
    }
}
