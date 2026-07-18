package com.xy.lucky.message.sensitive;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.sensitive.SensitiveWordRule;
import com.xy.lucky.sensitive.SensitiveWordRuleProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 从指定 Redis 集合键读取敏感词的词源。词库由 im-system（管理端）发布，本端只读；
 * 读失败降级空集（过滤器沿用旧词库），不影响消息主流程。
 */
public class RedisSetSensitiveWordProvider implements SensitiveWordRuleProvider {

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final String key;
    private final String fallbackKey;

    public RedisSetSensitiveWordProvider(StringRedisTemplate stringRedisTemplate, ObjectMapper objectMapper, String key) {
        this(stringRedisTemplate, objectMapper, key, null);
    }

    public RedisSetSensitiveWordProvider(StringRedisTemplate stringRedisTemplate,
                                         ObjectMapper objectMapper,
                                         String key,
                                         String fallbackKey) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.key = key;
        this.fallbackKey = fallbackKey;
    }

    @Override
    public Collection<SensitiveWordRule> loadRules() {
        try {
            Set<String> members = stringRedisTemplate.opsForSet().members(key);
            if ((members == null || members.isEmpty()) && fallbackKey != null) {
                members = stringRedisTemplate.opsForSet().members(fallbackKey);
            }
            if (members == null || members.isEmpty()) {
                return List.of();
            }
            return members.stream().map(this::parseRule).toList();
        } catch (Exception e) {
            // 必须抛出：过滤器以此区分“发布端确实清空词库”和“Redis 暂时不可用”。
            throw new IllegalStateException("读取 Redis 敏感词库[" + key + "]失败", e);
        }
    }

    private SensitiveWordRule parseRule(String member) {
        if (member == null || member.isBlank()) {
            return SensitiveWordRule.exact("", null);
        }
        String value = member.trim();
        if (!value.startsWith("{")) {
            // 兼容升级前 Redis Set 中的纯文本成员；旧实现支持跳过干扰字符，按模糊规则处理。
            return SensitiveWordRule.fuzzy(value, null);
        }
        try {
            JsonNode json = objectMapper.readTree(value);
            String word = json.path("word").asText("").trim();
            int matchType = json.path("matchType").asInt(1);
            JsonNode replacementNode = json.get("replaceWord");
            String replacement = replacementNode == null || replacementNode.isNull()
                    ? null : replacementNode.asText();
            return new SensitiveWordRule(word, matchType == 2, replacement);
        } catch (Exception malformed) {
            throw new IllegalStateException("Redis 敏感词规则格式非法: key=" + key, malformed);
        }
    }
}
