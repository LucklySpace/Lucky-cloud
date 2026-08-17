package com.xy.lucky.system.function.content.service;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 读取 im-message 写入的敏感词命中审计留痕（Redis List，最近在前），供管理端审计视图展示。
 * 键须与 im-message {@code SensitiveWordHitRecorder.AUDIT_KEY} 一致。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SensitiveHitAuditReader {

    /** 命中审计留痕列表键。 */
    public static final String AUDIT_KEY = RedisKeys.Sensitive.AUDIT;
    private static final int MAX_LIMIT = 500;

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    /** 取最近 {@code limit} 条命中留痕（上限 {@value #MAX_LIMIT}），非法留痕跳过。 */
    public List<SensitiveHitAuditVo> recent(int limit) {
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        List<String> raw = stringRedisTemplate.opsForList().range(AUDIT_KEY, 0, size - 1);
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<SensitiveHitAuditVo> result = new ArrayList<>(raw.size());
        for (String entry : raw) {
            try {
                result.add(objectMapper.readValue(entry, SensitiveHitAuditVo.class));
            } catch (Exception malformed) {
                log.debug("跳过非法敏感词审计留痕: {}", malformed.getMessage());
            }
        }
        return result;
    }

    public record SensitiveHitAuditVo(String userId, String scene, String target, String action,
                                      List<String> words, String snippet, long timestamp) {
    }
}
