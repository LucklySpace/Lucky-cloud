package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.properties.NettyProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisKeyCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RouteHeartbeatBatcherTest {

    private RouteHeartbeatBatcher batcher;

    @AfterEach
    void stopWorker() {
        if (batcher != null) {
            batcher.stop();
        }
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

        batcher = new RouteHeartbeatBatcher(redis, properties);
        List<byte[]> keys = List.of(bytes("im:user:1"), bytes("im:user:2"), bytes("im:user:3"));
        batcher.flushBatch(keys);

        verify(keyCommands, times(3)).expire(any(byte[].class), org.mockito.ArgumentMatchers.eq(123L));
        assertEquals(3, batcher.getRefreshed());
        assertEquals(0, batcher.getFailedBatches());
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

        assertTrue(batcher.refresh(bytes("im:user:1")));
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
            assertTrue(batcher.refresh(bytes("im:user:" + i)));
        }

        assertTrue(flushed.await(2, TimeUnit.SECONDS));
        assertEquals(100, batcher.getRefreshed());
        verify(redis, times(1)).executePipelined(any(RedisCallback.class));
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
