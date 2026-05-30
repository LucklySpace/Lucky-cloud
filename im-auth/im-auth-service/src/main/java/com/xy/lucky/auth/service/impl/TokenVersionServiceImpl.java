package com.xy.lucky.auth.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.xy.lucky.auth.service.TokenVersionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Optional;

/**
 * 令牌版本：Redis 权威 + 进程内极短 TTL 缓存，降低登录签发路径上的读放大。
 *
 * <p>使用 {@link org.springframework.data.redis.core.StringRedisTemplate} 与限流等热路径一致，
 * 避免 {@code RedisTemplate} 值序列化开销。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenVersionServiceImpl implements TokenVersionService {

    private static final String VERSION_KEY_PREFIX = "im:auth:token:version:";

    /**
     * 极短窗口：仅合并同用户短时间内的重复读；{@link #incrementVersion} 会立即失效对应条目。
     */
    private final Cache<String, Long> localVersionCache = Caffeine.newBuilder()
            .maximumSize(50_000)
            .expireAfterWrite(Duration.ofSeconds(3))
            .build();

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public long getCurrentVersion(String userId) {
        if (!StringUtils.hasText(userId)) {
            return 0L;
        }
        String key = userId.trim();
        return localVersionCache.get(key, this::loadVersionFromRedis);
    }

    private long loadVersionFromRedis(String userId) {
        String raw = stringRedisTemplate.opsForValue().get(VERSION_KEY_PREFIX + userId);
        if (!StringUtils.hasText(raw)) {
            return 0L;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            log.warn("令牌版本 Redis 值非数字: userId={}", userId);
            return 0L;
        }
    }

    @Override
    public long incrementVersion(String userId) {
        if (!StringUtils.hasText(userId)) {
            return 0L;
        }
        String key = userId.trim();
        String redisKey = VERSION_KEY_PREFIX + key;
        Long next = stringRedisTemplate.opsForValue().increment(redisKey, 1);
        long newVersion = Optional.ofNullable(next).orElse(0L);
        localVersionCache.invalidate(key);
        log.info("令牌版本递增: userId={}, newVersion={}", userId, newVersion);
        return newVersion;
    }

    @Override
    public boolean isVersionValid(String userId, long tokenVersion) {
        long current = getCurrentVersion(userId);
        boolean valid = tokenVersion >= current;
        if (!valid) {
            log.debug("令牌版本失效: userId={}, tokenVersion={}, currentVersion={}", userId, tokenVersion, current);
        }
        return valid;
    }
}
