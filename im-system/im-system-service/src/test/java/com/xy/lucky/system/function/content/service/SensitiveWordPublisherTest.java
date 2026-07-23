package com.xy.lucky.system.function.content.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordTypePo;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordAdminMapper;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordTypeAdminMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SensitiveWordPublisherTest {

    @Test
    void publishesOnlyEnabledTypeActionsAndPreservesRuleMetadata() throws Exception {
        ImSensitiveWordAdminMapper words = mock(ImSensitiveWordAdminMapper.class);
        ImSensitiveWordTypeAdminMapper types = mock(ImSensitiveWordTypeAdminMapper.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> sets = mock(SetOperations.class);
        ObjectMapper objectMapper = new ObjectMapper();
        Map<String, Set<String>> redisSets = new HashMap<>();

        when(types.selectList(any())).thenReturn(List.of(
                type(1L, (short) 1), type(2L, (short) 2), type(3L, (short) 3), type(4L, (short) 4)));
        when(words.selectList(any())).thenReturn(List.of(
                word("拦截词", 1L, (short) 1, null),
                word("替换词", 2L, (short) 2, "[隐藏]"),
                word("审核词", 3L, (short) 1, null),
                word("放行词", 4L, (short) 1, null)));
        when(redis.opsForSet()).thenReturn(sets);
        when(sets.add(anyString(), any(String[].class))).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            Set<String> values = Arrays.stream(invocation.getArguments())
                    .skip(1).map(String.class::cast).collect(java.util.stream.Collectors.toSet());
            redisSets.put(key, values);
            return (long) values.size();
        });
        doAnswer(invocation -> {
            String source = invocation.getArgument(0);
            String target = invocation.getArgument(1);
            redisSets.put(target, redisSets.remove(source));
            return null;
        }).when(redis).rename(anyString(), anyString());

        new SensitiveWordPublisher(words, types, redis, objectMapper).publish();

        JsonNode replacement = onlyRule(redisSets, SensitiveWordPublisher.RULES_WORDS_KEY, objectMapper);
        assertThat(replacement.path("word").asText()).isEqualTo("替换词");
        assertThat(replacement.path("matchType").asInt()).isEqualTo(2);
        assertThat(replacement.path("replaceWord").asText()).isEqualTo("[隐藏]");

        assertThat(redisSets.get(SensitiveWordPublisher.RULES_BLOCK_KEY)).hasSize(2);
        assertThat(redisSets.get(SensitiveWordPublisher.RULES_BLOCK_KEY).stream()
                .map(value -> parseWord(value, objectMapper))).containsExactlyInAnyOrder("拦截词", "审核词");
        assertThat(parseWord(redisSets.get(SensitiveWordPublisher.RULES_REVIEW_KEY).iterator().next(), objectMapper))
                .isEqualTo("审核词");
        assertThat(redisSets.get(SensitiveWordPublisher.WORDS_KEY)).containsExactly("替换词");
        assertThat(redisSets.get(SensitiveWordPublisher.BLOCK_KEY)).containsExactlyInAnyOrder("拦截词", "审核词");
        assertThat(redisSets.get(SensitiveWordPublisher.WHITELIST_KEY)).containsExactly("放行词");

        // 快照写入后必须广播刷新信号，驱动消费端秒级生效
        verify(redis).convertAndSend(eq(SensitiveWordPublisher.REFRESH_CHANNEL), anyString());
    }

    private static JsonNode onlyRule(Map<String, Set<String>> redisSets, String key, ObjectMapper mapper)
            throws Exception {
        assertThat(redisSets.get(key)).hasSize(1);
        return mapper.readTree(redisSets.get(key).iterator().next());
    }

    private static String parseWord(String json, ObjectMapper mapper) {
        try {
            return mapper.readTree(json).path("word").asText();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static ImSensitiveWordTypePo type(Long id, short action) {
        return new ImSensitiveWordTypePo().setId(id).setActionType(action);
    }

    private static ImSensitiveWordPo word(String value, Long typeId, short matchType, String replacement) {
        return new ImSensitiveWordPo().setWord(value).setTypeId(typeId)
                .setMatchType(matchType).setReplaceWord(replacement);
    }
}
