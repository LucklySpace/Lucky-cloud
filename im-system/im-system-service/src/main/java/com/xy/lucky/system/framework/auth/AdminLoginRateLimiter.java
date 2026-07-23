package com.xy.lucky.system.framework.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/** 登录失败尝试的 Redis 限流；按账号和来源地址分别计数，防止单账号爆破。 */
@Service
@RequiredArgsConstructor
public class AdminLoginRateLimiter {

    private static final int MAX_ATTEMPTS = 10;
    private static final Duration WINDOW = Duration.ofMinutes(5);
    private final StringRedisTemplate redis;

    public void check(String account, String clientIp) {
        ensureBelowLimit("account", account);
        ensureBelowLimit("ip", clientIp);
    }

    public void recordFailure(String account, String clientIp) {
        increment("account", account);
        increment("ip", clientIp);
    }

    private void ensureBelowLimit(String dimension, String value) {
        String key = "im:admin:login:attempt:" + dimension + ":" + digest(value);
        String current = redis.opsForValue().get(key);
        if (current != null && Long.parseLong(current) >= MAX_ATTEMPTS) {
            throw new SecurityException("登录尝试过于频繁，请稍后再试");
        }
    }

    private void increment(String dimension, String value) {
        String key = "im:admin:login:attempt:" + dimension + ":" + digest(value);
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, WINDOW);
        }
        if (count != null && count > MAX_ATTEMPTS) {
            throw new SecurityException("登录尝试过于频繁，请稍后再试");
        }
    }

    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(value).trim().toLowerCase(java.util.Locale.ROOT)
                            .getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
