package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.core.enums.RouteWriteMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisHashCommands;
import org.springframework.data.redis.connection.RedisKeyCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RouteHeartbeatBatcherTest {

    private RouteHeartbeatBatcher batcher;

    @AfterEach
    void stopWorker() {
        if (batcher != null) {
            batcher.stop();
        }
    }

    private static RouteHeartbeatKeys keys(String uid) {
        return new RouteHeartbeatKeys(
                ("im:user:" + uid).getBytes(StandardCharsets.UTF_8),
                ("im:route:0").getBytes(StandardCharsets.UTF_8),
                uid.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldPipelineAllRouteExpirations() {
        NettyProperties properties = new NettyProperties();
        properties.setRouteTtlSeconds(123);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        RedisKeyCommands keyCommands = mock(RedisKeyCommands.class);
        when(connection.keyCommands()).thenReturn(keyCommands);
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<Object> callback = invocation.getArgument(0);
            callback.doInRedis(connection);
            return List.of();
        });

        // 默认 write-mode = STRING_ONLY：只续期旧 String 键（EXPIRE）
        batcher = new RouteHeartbeatBatcher(redis, properties);
        batcher.flushBatch(List.of(keys("1"), keys("2"), keys("3")));

        verify(keyCommands, times(3)).expire(any(byte[].class), eq(123L));
        assertEquals(3, batcher.getRefreshed());
        assertEquals(0, batcher.getFailedBatches());
    }

    /**
     * HASH_ONLY 模式：只对 Hash 桶字段续期（HEXPIRE），不再碰旧 String 键。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldHExpireHashFieldsWhenHashOnly() {
        NettyProperties properties = new NettyProperties();
        properties.setRouteTtlSeconds(77);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        RedisKeyCommands keyCommands = mock(RedisKeyCommands.class);
        RedisHashCommands hashCommands = mock(RedisHashCommands.class);
        when(connection.keyCommands()).thenReturn(keyCommands);
        when(connection.hashCommands()).thenReturn(hashCommands);
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<Object> callback = invocation.getArgument(0);
            callback.doInRedis(connection);
            return List.of();
        });

        batcher = new RouteHeartbeatBatcher(redis, properties);
        ReflectionTestUtils.setField(batcher, "writeMode", RouteWriteMode.HASH_ONLY);
        batcher.flushBatch(List.of(keys("1"), keys("2")));

        verify(hashCommands, times(2)).hExpire(any(byte[].class), eq(77L), any(byte[].class));
        verify(keyCommands, never()).expire(any(byte[].class), org.mockito.ArgumentMatchers.anyLong());
    }

    /**
     * Hash 侧 HEXPIRE 对不存在的字段返回 -2（连接在线而 Hash 无路由，典型是切 write-mode 前登录的存量连接）
     * → 把该 userId 交给回填；返回 1 的不回填。双写时结果按「EXPIRE, HEXPIRE」成对对位。
     */
    @Test
    @SuppressWarnings("unchecked")
    void hExpireMinusTwo_triggersBackfillForThatUserOnly() {
        NettyProperties properties = new NettyProperties();
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        when(connection.keyCommands()).thenReturn(mock(RedisKeyCommands.class));
        when(connection.hashCommands()).thenReturn(mock(RedisHashCommands.class));
        // DUAL_HASH_PRIMARY：每条 [EXPIRE 结果, HEXPIRE 结果]；uid=2 的字段不存在
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            ((RedisCallback<Object>) invocation.getArgument(0)).doInRedis(connection);
            return List.of(Boolean.TRUE, List.of(1L), Boolean.FALSE, List.of(-2L), Boolean.TRUE, List.of(1L));
        });
        RouteBackfiller backfiller = mock(RouteBackfiller.class);

        batcher = new RouteHeartbeatBatcher(redis, properties, backfiller);
        ReflectionTestUtils.setField(batcher, "writeMode", RouteWriteMode.DUAL_HASH_PRIMARY);
        batcher.flushBatch(List.of(keys("1"), keys("2"), keys("3")));

        verify(backfiller, times(1)).backfillAsync("2");
        verify(backfiller, never()).backfillAsync("1");
        verify(backfiller, never()).backfillAsync("3");
        assertEquals(1, batcher.getBackfillRequested());
    }

    /** HASH_ONLY 单命令对位；结果长度对不上（驱动/mock 差异）时保守不回填。 */
    @Test
    @SuppressWarnings("unchecked")
    void hashOnly_alignsSingleResultPerEntry_andSkipsOnLengthMismatch() {
        NettyProperties properties = new NettyProperties();
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        when(connection.hashCommands()).thenReturn(mock(RedisHashCommands.class));
        RouteBackfiller backfiller = mock(RouteBackfiller.class);
        batcher = new RouteHeartbeatBatcher(redis, properties, backfiller);
        ReflectionTestUtils.setField(batcher, "writeMode", RouteWriteMode.HASH_ONLY);

        when(redis.executePipelined(any(RedisCallback.class))).thenReturn(List.of(List.of(-2L), List.of(1L)));
        batcher.flushBatch(List.of(keys("7"), keys("8")));
        verify(backfiller).backfillAsync("7");
        verify(backfiller, never()).backfillAsync("8");

        when(redis.executePipelined(any(RedisCallback.class))).thenReturn(List.of());
        batcher.flushBatch(List.of(keys("9")));
        verify(backfiller, never()).backfillAsync("9");
    }

    /** STRING_ONLY 不碰 Hash，自然也没有回填。 */
    @Test
    @SuppressWarnings("unchecked")
    void stringOnly_neverBackfills() {
        NettyProperties properties = new NettyProperties();
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.executePipelined(any(RedisCallback.class))).thenReturn(List.of(Boolean.FALSE));
        RouteBackfiller backfiller = mock(RouteBackfiller.class);
        batcher = new RouteHeartbeatBatcher(redis, properties, backfiller);

        batcher.flushBatch(List.of(keys("1")));

        verify(backfiller, never()).backfillAsync(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void refreshShouldBeNonBlockingAndProcessedByWorker() throws Exception {
        NettyProperties properties = new NettyProperties();
        properties.setHeartbeatRefreshQueueCapacity(8);
        properties.setHeartbeatRefreshBatchSize(8);
        properties.setHeartbeatRefreshFlushIntervalMs(5);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        CountDownLatch flushed = new CountDownLatch(1);
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            flushed.countDown();
            return List.of();
        });

        batcher = new RouteHeartbeatBatcher(redis, properties);
        batcher.start();

        assertTrue(batcher.refresh(keys("1")));
        assertTrue(flushed.await(2, TimeUnit.SECONDS));
        assertEquals(1, batcher.getAccepted());
        assertEquals(1, batcher.getRefreshed());
        assertEquals(0, batcher.getRejected());
    }

    @Test
    @SuppressWarnings("unchecked")
    void workerShouldCoalesceEvenlyArrivingHeartbeatsIntoOnePipeline() throws Exception {
        NettyProperties properties = new NettyProperties();
        properties.setHeartbeatRefreshQueueCapacity(256);
        properties.setHeartbeatRefreshBatchSize(100);
        properties.setHeartbeatRefreshFlushIntervalMs(100);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        CountDownLatch flushed = new CountDownLatch(1);
        when(redis.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            flushed.countDown();
            return List.of();
        });

        batcher = new RouteHeartbeatBatcher(redis, properties);
        batcher.start();
        for (int i = 0; i < 100; i++) {
            assertTrue(batcher.refresh(keys(String.valueOf(i))));
        }

        assertTrue(flushed.await(2, TimeUnit.SECONDS));
        assertEquals(100, batcher.getRefreshed());
        verify(redis, times(1)).executePipelined(any(RedisCallback.class));
    }
}
