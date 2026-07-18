package com.xy.lucky.leaf.config;

import com.alibaba.cloud.nacos.NacosConfigManager;
import com.alibaba.nacos.api.config.ConfigService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NacosSnowflakeWorkerIdAllocatorTest {

    /** 有效期 = 上次续租时刻 + (TTL 90s - 安全裕度 15s) = +75s。 */
    private static final long VALIDITY_WINDOW_MS = (90L - 15L) * 1000L;

    @Mock
    private NacosConfigManager nacosConfigManager;
    @Mock
    private ConfigService configService;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RBucket<String> worker0Lease;
    @Mock
    private RBucket<String> worker1Lease;
    @Mock
    private RBucket<String> worker5Lease;

    @Test
    void filterActiveWorkerIdsShouldDropStaleNacosIdsWithoutLease() {
        when(nacosConfigManager.getConfigService()).thenReturn(configService);
        when(redissonClient.<String>getBucket("leaf:snowflake:worker:0")).thenReturn(worker0Lease);
        when(redissonClient.<String>getBucket("leaf:snowflake:worker:1")).thenReturn(worker1Lease);
        when(worker0Lease.isExists()).thenReturn(false);
        when(worker1Lease.isExists()).thenReturn(true);

        NacosSnowflakeWorkerIdAllocator allocator = new NacosSnowflakeWorkerIdAllocator(nacosConfigManager);
        ReflectionTestUtils.setField(allocator, "redissonClient", redissonClient);

        assertThat(allocator.filterActiveWorkerIds(List.of(0L, 1L))).containsExactly(1L);
    }

    /** 续租时发现 owner 已非本实例（租约易主）→ 立即 fence：workerId 归 -1，isIssuable 转 false。 */
    @Test
    void renewOrDetectLossFencesWhenOwnershipLost() {
        NacosSnowflakeWorkerIdAllocator allocator = heldAllocatorOnWorker5();
        ReflectionTestUtils.setField(allocator, "leaseGoodThroughMillis", Long.MAX_VALUE);
        when(redissonClient.<String>getBucket("leaf:snowflake:worker:5")).thenReturn(worker5Lease);
        when(worker5Lease.get()).thenReturn("another-instance");

        boolean healthy = allocator.renewOrDetectLoss();

        assertThat(healthy).isFalse();
        assertThat(allocator.getWorkerId()).isEqualTo(-1L);
        assertThat(allocator.isIssuable(5L, System.currentTimeMillis())).isFalse();
    }

    /** 正常续租：owner 是本实例 → 续租成功并把「保证有效」窗口前移到 now + 75s；发号闸门随之更新。 */
    @Test
    void renewOrDetectLossRenewsAndAdvancesValidityWhenOwned() {
        NacosSnowflakeWorkerIdAllocator allocator = heldAllocatorOnWorker5();
        AtomicLong now = new AtomicLong(1_000_000L);
        ReflectionTestUtils.setField(allocator, "clock", (LongSupplier) now::get);
        String instanceId = (String) ReflectionTestUtils.getField(allocator, "instanceId");
        when(redissonClient.<String>getBucket("leaf:snowflake:worker:5")).thenReturn(worker5Lease);
        when(worker5Lease.get()).thenReturn(instanceId);

        boolean healthy = allocator.renewOrDetectLoss();

        assertThat(healthy).isTrue();
        verify(worker5Lease).set(instanceId, 90L, TimeUnit.SECONDS);
        assertThat(allocator.isIssuable(5L, now.get())).isTrue();
        assertThat(allocator.isIssuable(5L, now.get() + VALIDITY_WINDOW_MS - 1)).isTrue();
        assertThat(allocator.isIssuable(5L, now.get() + VALIDITY_WINDOW_MS)).isFalse(); // 越过有效期即熔断
        assertThat(allocator.isIssuable(4L, now.get())).isFalse();                      // workerId 不匹配
    }

    /** Redis 抖动但仍在有效期内：容忍本次续租失败，不误 fence（等下一周期重试）。 */
    @Test
    void renewOrDetectLossToleratesTransientRedisBlipWithinValidity() {
        NacosSnowflakeWorkerIdAllocator allocator = heldAllocatorOnWorker5();
        AtomicLong now = new AtomicLong(1_000_000L);
        ReflectionTestUtils.setField(allocator, "clock", (LongSupplier) now::get);
        ReflectionTestUtils.setField(allocator, "leaseGoodThroughMillis", now.get() + 10_000L);
        when(redissonClient.<String>getBucket("leaf:snowflake:worker:5")).thenReturn(worker5Lease);
        when(worker5Lease.get()).thenThrow(new RuntimeException("redis unreachable"));

        boolean healthy = allocator.renewOrDetectLoss();

        assertThat(healthy).isTrue();
        assertThat(allocator.getWorkerId()).isEqualTo(5L);
        assertThat(allocator.isIssuable(5L, now.get())).isTrue();
    }

    /** Redis 持续不可达且已越过有效期：主动 fence（在租约可能被他实例抢走之前停止发号）。 */
    @Test
    void renewOrDetectLossFencesWhenRedisDownAndValidityLapsed() {
        NacosSnowflakeWorkerIdAllocator allocator = heldAllocatorOnWorker5();
        AtomicLong now = new AtomicLong(1_000_000L);
        ReflectionTestUtils.setField(allocator, "clock", (LongSupplier) now::get);
        ReflectionTestUtils.setField(allocator, "leaseGoodThroughMillis", now.get() - 1L);
        when(redissonClient.<String>getBucket("leaf:snowflake:worker:5")).thenReturn(worker5Lease);
        when(worker5Lease.get()).thenThrow(new RuntimeException("redis unreachable"));

        boolean healthy = allocator.renewOrDetectLoss();

        assertThat(healthy).isFalse();
        assertThat(allocator.getWorkerId()).isEqualTo(-1L);
        assertThat(allocator.isIssuable(5L, now.get())).isFalse();
    }

    /** 造一个已持有 workerId=5 租约的 allocator（Redis 已注入，Nacos 未使用）。 */
    private NacosSnowflakeWorkerIdAllocator heldAllocatorOnWorker5() {
        NacosSnowflakeWorkerIdAllocator allocator = new NacosSnowflakeWorkerIdAllocator(nacosConfigManager);
        ReflectionTestUtils.setField(allocator, "redissonClient", redissonClient);
        ReflectionTestUtils.setField(allocator, "workerId", 5L);
        return allocator;
    }
}
