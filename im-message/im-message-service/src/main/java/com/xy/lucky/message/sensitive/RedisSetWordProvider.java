package com.xy.lucky.message.sensitive;

import com.xy.lucky.sensitive.SensitiveWordProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 从 Redis 集合键读取<b>纯文本词</b>的词源（如白名单短语库）。词库由 im-system 发布、本端只读。
 * <p>读失败必须抛出（而非降级空集），让过滤器区分「发布端确实清空」与「Redis 暂不可用」——
 * 后者应保留上一份词库，不能因一次抖动把白名单清空导致误杀骤增。
 */
public class RedisSetWordProvider implements SensitiveWordProvider {

    private final StringRedisTemplate stringRedisTemplate;
    private final String key;

    public RedisSetWordProvider(StringRedisTemplate stringRedisTemplate, String key) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.key = key;
    }

    @Override
    public Collection<String> loadWords() {
        try {
            Set<String> members = stringRedisTemplate.opsForSet().members(key);
            return members == null || members.isEmpty() ? List.of() : List.copyOf(members);
        } catch (Exception e) {
            throw new IllegalStateException("读取 Redis 词库[" + key + "]失败", e);
        }
    }
}
