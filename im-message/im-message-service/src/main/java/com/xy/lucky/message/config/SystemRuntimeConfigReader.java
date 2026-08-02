package com.xy.lucky.message.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SystemRuntimeConfigReader {
    public static final String CONFIG_HASH = "im:system:config:all";
    private static final Duration LOCAL_TTL = Duration.ofSeconds(5);

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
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
            String value = parseValue(payload == null ? null : String.valueOf(payload));
            localCache.put(key, new CacheItem(value, now + LOCAL_TTL.toMillis()));
            return value;
        } catch (Exception e) {
            log.warn("读取系统运行参数失败，使用默认值: key={}", key, e);
            localCache.put(key, new CacheItem(null, now + LOCAL_TTL.toMillis()));
            return null;
        }
    }

    private String parseValue(String payload) throws Exception {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        JsonNode root = objectMapper.readTree(payload);
        JsonNode value = root.get("value");
        return value == null || value.isNull() ? null : value.asText();
    }

    private record CacheItem(String value, long expiresAt) {
    }
}
