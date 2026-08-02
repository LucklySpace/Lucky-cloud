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
    void nullRouteStrategyFallsBackToRoundRobin() {
        assertThat(RemoteJobExecutor.loadbalanceOf(null)).isEqualTo(LoadbalanceRules.ROUND_ROBIN);
    }
}
