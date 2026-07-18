package com.xy.lucky.message.sensitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.sensitive.SensitiveWordRule;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collection;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisSetSensitiveWordProviderTest {

    @Test
    void readsStructuredRulesAndLegacyMembers() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> sets = mock(SetOperations.class);
        when(redis.opsForSet()).thenReturn(sets);
        when(sets.members("rules")).thenReturn(Set.of(
                "{\"word\":\"广告词\",\"matchType\":1,\"replaceWord\":\"[广告]\"}",
                "旧版词"));

        Collection<SensitiveWordRule> rules =
                new RedisSetSensitiveWordProvider(redis, new ObjectMapper(), "rules").loadRules();

        assertThat(rules).containsExactlyInAnyOrder(
                SensitiveWordRule.exact("广告词", "[广告]"),
                SensitiveWordRule.fuzzy("旧版词", null));
    }

    @Test
    void redisFailureIsNotMisreportedAsEmptyDictionary() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForSet()).thenThrow(new IllegalStateException("down"));

        RedisSetSensitiveWordProvider provider =
                new RedisSetSensitiveWordProvider(redis, new ObjectMapper(), "rules");

        assertThatThrownBy(provider::loadRules)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("读取 Redis 敏感词库");
    }

    @Test
    void fallsBackToLegacyKeyBeforeV2PublisherIsDeployed() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> sets = mock(SetOperations.class);
        when(redis.opsForSet()).thenReturn(sets);
        when(sets.members("v2")).thenReturn(Set.of());
        when(sets.members("legacy")).thenReturn(Set.of("旧词库"));

        Collection<SensitiveWordRule> rules =
                new RedisSetSensitiveWordProvider(redis, new ObjectMapper(), "v2", "legacy").loadRules();

        assertThat(rules).containsExactly(SensitiveWordRule.fuzzy("旧词库", null));
    }
}
