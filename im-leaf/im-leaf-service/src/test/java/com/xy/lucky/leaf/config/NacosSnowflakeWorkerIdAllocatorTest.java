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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NacosSnowflakeWorkerIdAllocatorTest {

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
}
