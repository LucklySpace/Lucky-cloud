package com.xy.lucky.gateway.auth;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.xy.lucky.gateway.config.GatewayAuthProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 网关进程内 token 鉴权缓存（短 TTL 正结果缓存）。
 *
 * <p>目的：高频热路径上，同一有效令牌在 {@code tokenCacheTtlSeconds} 窗口内只做一次完整校验
 * （验签 + 黑名单 + 版本），窗口内的后续请求直接命中缓存，跳过验签 CPU 与两次 Redis 读，显著削减
 * 重复校验带来的读放大。防重放 nonce 仍每请求校验（不缓存）。
 *
 * <p>一致性代价（有上限）：登出/改密/强制下线/封禁在网关最长延迟一个 TTL 生效。缓存条目同时受
 * 令牌真实 {@code exp} 约束——即便未到 TTL，只要过了令牌自身过期时刻即判失效，绝不放行过期令牌。
 * 仅缓存「校验通过」的正结果；非法/被拒令牌不入缓存。可通过 {@code token-cache-enabled=false} 关闭，
 * 恢复「撤销即时生效」。
 */
@Component
public class TokenAuthCache {

    private final boolean enabled;
    private final Cache<String, Entry> cache;

    public TokenAuthCache(GatewayAuthProperties properties) {
        GatewayAuthProperties.Auth auth = properties.getAuth();
        this.enabled = auth.isTokenCacheEnabled() && auth.getTokenCacheTtlSeconds() > 0;
        this.cache = enabled
                ? Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofSeconds(auth.getTokenCacheTtlSeconds()))
                    .maximumSize(Math.max(1, auth.getTokenCacheMaxSize()))
                    .build()
                : null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 命中且未过令牌真实 exp → 返回缓存的 userId；未命中/已过 exp → 返回 {@code null}。
     * 过 exp 的条目顺手驱逐，避免占位到 TTL 结束。
     */
    public String hitUserId(String token) {
        if (!enabled) {
            return null;
        }
        Entry entry = cache.getIfPresent(token);
        if (entry == null) {
            return null;
        }
        if (System.currentTimeMillis() >= entry.expiresAtMillis()) {
            cache.invalidate(token);
            return null;
        }
        return entry.userId();
    }

    /** 缓存一次校验通过的正结果；仅当令牌真实 exp 仍在未来时缓存。 */
    public void store(String token, String userId, long realExpiresAtMillis) {
        if (!enabled || realExpiresAtMillis <= System.currentTimeMillis()) {
            return;
        }
        cache.put(token, new Entry(userId, realExpiresAtMillis));
    }

    private record Entry(String userId, long expiresAtMillis) {
    }
}
