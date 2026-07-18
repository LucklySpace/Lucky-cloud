package com.xy.lucky.system.function.content.service;

import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SensitiveWordHitStatsTest {

    @Test
    void addsRealtimeRedisCountToDatabaseBaseline() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashes);
        when(hashes.get("im:sensitive:hits", "测试词")).thenReturn("4");
        ImSensitiveWordPo word = new ImSensitiveWordPo().setWord("测试词").setHitCount(3L);

        new SensitiveWordHitStats(redis).apply(List.of(word));

        assertThat(word.getHitCount()).isEqualTo(7L);
    }
}
