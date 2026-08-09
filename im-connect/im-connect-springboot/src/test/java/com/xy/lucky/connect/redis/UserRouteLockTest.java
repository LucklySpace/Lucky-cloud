//package com.xy.lucky.connect.redis;
//
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//import org.springframework.data.redis.core.StringRedisTemplate;
//import org.springframework.data.redis.core.ValueOperations;
//import org.springframework.data.redis.core.script.RedisScript;
//import org.springframework.test.util.ReflectionTestUtils;
//
//import java.time.Duration;
//import java.util.List;
//import java.util.concurrent.atomic.AtomicInteger;
//
//import static org.assertj.core.api.Assertions.assertThat;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.ArgumentMatchers.anyList;
//import static org.mockito.ArgumentMatchers.eq;
//import static org.mockito.Mockito.mock;
//import static org.mockito.Mockito.never;
//import static org.mockito.Mockito.times;
//import static org.mockito.Mockito.verify;
//import static org.mockito.Mockito.when;
//
//@SuppressWarnings("unchecked")
//class UserRouteLockTest {
//
//    private UserRouteLock lock;
//    private StringRedisTemplate redis;
//    private ValueOperations<String, String> valueOps;
//
//    @BeforeEach
//    void setUp() {
//        lock = new UserRouteLock(mockRedis());
//        ReflectionTestUtils.setField(lock, "lockTtlMs", 2000L);
//        ReflectionTestUtils.setField(lock, "maxWaitMs", 0L);   // 抢不到即快速降级，避免测试等待
//        ReflectionTestUtils.setField(lock, "retryIntervalMs", 1L);
//    }
//
//    private StringRedisTemplate mockRedis() {
//        redis = mock(StringRedisTemplate.class);
//        valueOps = mock(ValueOperations.class);
//        when(redis.opsForValue()).thenReturn(valueOps);
//        return redis;
//    }
//
//    @Test
//    void runsRmwUnderLockAndReleasesWhenAcquired() {
//        when(valueOps.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(true);
//        AtomicInteger ran = new AtomicInteger();
//
//        lock.runExclusive("u1", ran::incrementAndGet);
//
//        assertThat(ran.get()).isEqualTo(1);
//        // 抢到锁 → 加锁写入本组 token
//        verify(valueOps).setIfAbsent(eq("im:user:route:lock:u1"), any(), any(Duration.class));
//        // 释放脚本执行一次
//        verify(redis, times(1)).execute(any(RedisScript.class), anyList(), any());
//        assertThat(lock.getDegradedCount()).isZero();
//    }
//
//    @Test
//    void degradesToLocklessRunButStillExecutesWhenNotAcquired() {
//        when(valueOps.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(false);
//        AtomicInteger ran = new AtomicInteger();
//
//        lock.runExclusive("u1", ran::incrementAndGet);
//
//        // 关键：抢不到锁也要执行 RMW（保可用），但不得执行释放脚本（本次未持锁）
//        assertThat(ran.get()).isEqualTo(1);
//        assertThat(lock.getDegradedCount()).isEqualTo(1);
//        verify(redis, never()).execute(any(RedisScript.class), anyList(), any());
//    }
//
//    @Test
//    void degradesOnRedisFailureAndStillExecutes() {
//        when(valueOps.setIfAbsent(any(), any(), any(Duration.class)))
//                .thenThrow(new RuntimeException("redis down"));
//        AtomicInteger ran = new AtomicInteger();
//
//        lock.runExclusive("u1", ran::incrementAndGet);
//
//        assertThat(ran.get()).isEqualTo(1);
//        assertThat(lock.getDegradedCount()).isEqualTo(1);
//        verify(redis, never()).execute(any(RedisScript.class), anyList(), any());
//    }
//
//    @Test
//    void blankUserIdRunsRmwWithoutTouchingRedis() {
//        AtomicInteger ran = new AtomicInteger();
//
//        lock.runExclusive("", ran::incrementAndGet);
//
//        assertThat(ran.get()).isEqualTo(1);
//        verify(redis, never()).opsForValue();
//        verify(redis, never()).execute(any(RedisScript.class), anyList(), any());
//    }
//}
