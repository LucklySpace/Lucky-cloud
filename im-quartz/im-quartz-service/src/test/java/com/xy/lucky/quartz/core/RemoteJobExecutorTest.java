package com.xy.lucky.quartz.core;

import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import org.apache.dubbo.common.constants.LoadbalanceRules;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 路由策略 → Dubbo loadbalance 映射:每个 RouteStrategy 都要落到对应的 Dubbo 规则,
 * null/缺省回落轮询——错映射会让「按策略选执行器」静默失效。
 */
class RemoteJobExecutorTest {

    @Test
    void mapsEachRouteStrategyToDubboLoadbalance() {
        assertThat(RemoteJobExecutor.loadbalanceOf(RouteStrategy.ROUND_ROBIN)).isEqualTo(LoadbalanceRules.ROUND_ROBIN);
        assertThat(RemoteJobExecutor.loadbalanceOf(RouteStrategy.RANDOM)).isEqualTo(LoadbalanceRules.RANDOM);
        assertThat(RemoteJobExecutor.loadbalanceOf(RouteStrategy.LEAST_ACTIVE)).isEqualTo(LoadbalanceRules.LEAST_ACTIVE);
        assertThat(RemoteJobExecutor.loadbalanceOf(RouteStrategy.CONSISTENT_HASH)).isEqualTo(LoadbalanceRules.CONSISTENT_HASH);
    }

    @Test
    void shardingBroadcastDoesNotUseLoadbalanceSelection() {
        // 广播不经 LB 选点(逐实例定向调用),其注册中心引用只用于目录发现,LB 退化为轮询即可
        assertThat(RemoteJobExecutor.loadbalanceOf(RouteStrategy.SHARDING_BROADCAST)).isEqualTo(LoadbalanceRules.ROUND_ROBIN);
    }

    @Test
    void nullRouteStrategyFallsBackToRoundRobin() {
        assertThat(RemoteJobExecutor.loadbalanceOf(null)).isEqualTo(LoadbalanceRules.ROUND_ROBIN);
    }
}
