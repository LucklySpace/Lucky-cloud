package com.xy.lucky.system.function.content.service;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/** 将消息侧 Redis 实时命中数叠加到管理页的数据库基线计数。 */
@Slf4j
@Component
public class SensitiveWordHitStats {

    private static final String HIT_COUNT_KEY = RedisKeys.Sensitive.HITS;

    private final StringRedisTemplate redisTemplate;

    public SensitiveWordHitStats(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void apply(List<ImSensitiveWordPo> words) {
        if (words == null || words.isEmpty()) {
            return;
        }
        try {
            for (ImSensitiveWordPo word : words) {
                Object pending = redisTemplate.opsForHash().get(HIT_COUNT_KEY, word.getWord());
                long realtime = pending == null ? 0L : Long.parseLong(pending.toString());
                word.setHitCount(Math.max(0L, word.getHitCount() == null ? 0L : word.getHitCount()) + realtime);
            }
        } catch (RuntimeException failure) {
            log.warn("读取敏感词实时命中统计失败，管理页暂只展示数据库计数: {}", failure.getMessage());
        }
    }

    public void remove(String word) {
        if (word == null || word.isBlank()) {
            return;
        }
        try {
            redisTemplate.opsForHash().delete(HIT_COUNT_KEY, word);
        } catch (RuntimeException failure) {
            log.warn("删除敏感词命中统计失败: word={}, error={}", word, failure.getMessage());
        }
    }
}
