package com.xy.lucky.message.sensitive;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisHashCommands;
import org.springframework.data.redis.connection.RedisListCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SensitiveWordHitRecorderTest {

    @Test
    @SuppressWarnings("unchecked")
    void aggregatesHitsBeforeWritingRedisPipeline() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        RedisHashCommands hashes = mock(RedisHashCommands.class);
        when(connection.hashCommands()).thenReturn(hashes);
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<Object> callback = invocation.getArgument(0);
            callback.doInRedis(connection);
            return List.of();
        });
        SensitiveWordHitRecorder recorder = new SensitiveWordHitRecorder(redis);

        recorder.record(List.of("广告词", "广告词", "拦截词"));
        recorder.flush();

        byte[] key = SensitiveWordHitRecorder.HIT_COUNT_KEY.getBytes(StandardCharsets.UTF_8);
        verify(hashes).hIncrBy(aryEq(key), aryEq("广告词".getBytes(StandardCharsets.UTF_8)), eq(2L));
        verify(hashes).hIncrBy(aryEq(key), aryEq("拦截词".getBytes(StandardCharsets.UTF_8)), eq(1L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void flushesAuditsToBoundedList() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        RedisListCommands lists = mock(RedisListCommands.class);
        when(connection.listCommands()).thenReturn(lists);
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<Object> callback = invocation.getArgument(0);
            callback.doInRedis(connection);
            return List.of();
        });
        SensitiveWordHitRecorder recorder = new SensitiveWordHitRecorder(redis);

        String audit = "{\"userId\":\"u1\",\"action\":\"block\"}";
        recorder.recordAudit(audit);
        recorder.flush();

        byte[] key = SensitiveWordHitRecorder.AUDIT_KEY.getBytes(StandardCharsets.UTF_8);
        // LPUSH 新在前 + LTRIM 环形封顶最近 1000 条
        verify(lists).lPush(aryEq(key), aryEq(audit.getBytes(StandardCharsets.UTF_8)));
        verify(lists).lTrim(aryEq(key), eq(0L), eq(999L));
    }
}
