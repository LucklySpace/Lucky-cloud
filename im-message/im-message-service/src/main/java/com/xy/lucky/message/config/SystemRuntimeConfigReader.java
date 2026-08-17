package com.xy.lucky.message.config;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IM 运行时配置读取器（业务库 im_config）。
 *
 * <p>消息类开关（max-length / image.enabled / voice.enabled / recall.* / sensitive-filter…）已统一到
 * 业务库 {@code im_config}，由 im-system 发布到 Redis 快照 {@code im:config:all}（Hash，field=config_key、
 * value=config_value 裸串）。本类只读快照、不直连库；本地短缓存削峰，Redis 异常时回退调用方默认值，
 * 不影响主链路。
 *
 * <p>注意：{@code im:config:all} 的 value 是<b>裸串</b>（如 {@code "true"} / {@code "500"}），与管理库
 * {@code sys_config} 的 {@code im:system:config:all}（行包装 JSON）不同，此处直接按 boolean/number 解析。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SystemRuntimeConfigReader {
    public static final String CONFIG_HASH = RedisKeys.Config.ALL;
    private static final Duration LOCAL_TTL = Duration.ofSeconds(5);

    private final StringRedisTemplate stringRedisTemplate;
    private final Map<String, CacheItem> localCache = new ConcurrentHashMap<>();

    public boolean getBoolean(String key, boolean defaultValue) {
        String raw = getValue(key);
        return raw == null ? defaultValue : Boolean.parseBoolean(raw);
    }

    public int getInt(String key, int defaultValue) {
        String raw = getValue(key);
        if (raw == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            log.warn("event=message.config action=parse-int status=fallback key={} valueLength={}", key, raw.length());
            return defaultValue;
        }
    }

    private String getValue(String key) {
        long now = System.currentTimeMillis();
        CacheItem cached = localCache.get(key);
        if (cached != null && cached.expiresAt() > now) {
            return cached.value();
        }
        try {
            Object payload = stringRedisTemplate.opsForHash().get(CONFIG_HASH, key);
            String value = payload == null ? null : String.valueOf(payload);
            if (value != null && value.isBlank()) {
                value = null;
            }
            localCache.put(key, new CacheItem(value, now + LOCAL_TTL.toMillis()));
            return value;
        } catch (Exception e) {
            log.warn("读取 IM 运行时配置失败，使用默认值: key={}", key, e);
            localCache.put(key, new CacheItem(null, now + LOCAL_TTL.toMillis()));
            return null;
        }
    }

    private record CacheItem(String value, long expiresAt) {
    }
}
