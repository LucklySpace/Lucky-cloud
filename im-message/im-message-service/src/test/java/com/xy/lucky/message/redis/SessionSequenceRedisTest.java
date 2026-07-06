package com.xy.lucky.message.redis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionSequenceRedisTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    private SessionSequenceRedis sessionSequenceRedis;

    @BeforeEach
    void setUp() {
        sessionSequenceRedis = new SessionSequenceRedis(stringRedisTemplate);
    }

    @Test
    void incrementShouldUseNeedBaselineSentinelWhenBaselineNull() {
        when(stringRedisTemplate.execute(any(RedisScript.class), any(List.class), any(String.class))).thenReturn(-1L);

        long result = sessionSequenceRedis.increment("im:message:session:sequence:1", null);

        assertEquals(-1L, result);
        ArgumentCaptor<String> argCaptor = ArgumentCaptor.forClass(String.class);
        verify(stringRedisTemplate).execute(any(RedisScript.class), eq(List.of("im:message:session:sequence:1")), argCaptor.capture());
        assertEquals(SessionSequenceRedis.NEED_BASELINE, argCaptor.getValue());
    }

    @Test
    void incrementShouldPassPersistedBaselineForColdStart() {
        when(stringRedisTemplate.execute(any(RedisScript.class), any(List.class), any(String.class))).thenReturn(8L);

        long result = sessionSequenceRedis.increment("im:message:session:sequence:900", 7L);

        assertEquals(8L, result);
        verify(stringRedisTemplate).execute(any(RedisScript.class), eq(List.of("im:message:session:sequence:900")), eq("7"));
    }
}
