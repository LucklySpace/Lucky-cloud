package com.xy.lucky.auth.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 定向长连接:同用户恒得同一首选节点(HRW)、节点变更仅局部迁移、灰度泳道隔离。
 */
class ConnectEndpointDirectorTest {

    private final ConnectEndpointDirector director = new ConnectEndpointDirector();

    private static ServiceInstance broker(String brokerId, String host, int port, String grayVersion) {
        Map<String, String> md = new HashMap<>();
        md.put("brokerId", brokerId);
        if (grayVersion != null) {
            md.put("gray-version", grayVersion);
        }
        return new DefaultServiceInstance(brokerId + ":" + port, "im-connect", host, port, false, md);
    }

    private static ServiceInstance broker(String brokerId, String region, int connections, int capacity) {
        Map<String, String> md = new HashMap<>();
        md.put("brokerId", brokerId);
        md.put("region", region);
        md.put("connection_count", String.valueOf(connections));
        md.put("maxConnections", String.valueOf(capacity));
        return new DefaultServiceInstance(brokerId, "im-connect", brokerId + ".internal", 19000, false, md);
    }

    private List<ServiceInstance> cluster() {
        return List.of(
                broker("b1", "10.0.0.1", 19000, null),
                broker("b2", "10.0.0.2", 19000, null),
                broker("b3", "10.0.0.3", 19000, null));
    }

    /** 同一用户多次定向,首选与整个次序完全一致(确定性 = 定向)。 */
    @Test
    void sameUserAlwaysGetsSamePreferredBroker() {
        List<ServiceInstance> first = director.direct(cluster(), "10001", null);
        for (int i = 0; i < 20; i++) {
            assertThat(director.direct(cluster(), "10001", null)).isEqualTo(first);
        }
        assertThat(first).hasSize(3);
    }

    /** 不同用户分散到不同首选(哈希均匀性的弱断言:1000 用户不应全落一个节点)。 */
    @Test
    void usersSpreadAcrossBrokers() {
        Map<String, Integer> hits = new HashMap<>();
        for (int u = 0; u < 1000; u++) {
            ServiceInstance preferred = director.direct(cluster(), "user-" + u, null).get(0);
            hits.merge(preferred.getMetadata().get("brokerId"), 1, Integer::sum);
        }
        assertThat(hits).hasSize(3);
        hits.values().forEach(count -> assertThat(count).isBetween(200, 500));
    }

    /** HRW 核心性质:摘除一个「非首选」节点,该用户的首选不变(节点变更仅 ~1/N 用户迁移)。 */
    @Test
    void removingOtherBrokerKeepsPreferredStable() {
        List<ServiceInstance> all = cluster();
        for (int u = 0; u < 200; u++) {
            String uid = "user-" + u;
            String preferred = director.direct(all, uid, null).get(0).getMetadata().get("brokerId");
            String toRemove = preferred.equals("b1") ? "b2" : "b1";
            List<ServiceInstance> shrunk = all.stream()
                    .filter(i -> !i.getMetadata().get("brokerId").equals(toRemove))
                    .toList();
            assertThat(director.direct(shrunk, uid, null).get(0).getMetadata().get("brokerId"))
                    .as("uid=%s 首选未被摘除,定向必须不变", uid)
                    .isEqualTo(preferred);
        }
    }

    /** 灰度用户只定向到同标签金丝雀节点;稳定用户绝不落到金丝雀。 */
    @Test
    void grayLaneIsolation() {
        List<ServiceInstance> mixed = List.of(
                broker("b1", "10.0.0.1", 19000, null),
                broker("b2", "10.0.0.2", 19000, null),
                broker("bg", "10.0.0.9", 19000, "gray"));

        List<ServiceInstance> grayResult = director.direct(mixed, "10001", "gray");
        assertThat(grayResult).hasSize(1);
        assertThat(grayResult.get(0).getMetadata().get("brokerId")).isEqualTo("bg");

        director.direct(mixed, "10001", null).forEach(i ->
                assertThat(i.getMetadata().get("gray-version")).isNull());
    }

    /** 灰度标签无对应节点 → 回退稳定(灰度永不打断服务)。 */
    @Test
    void grayFallsBackToStableWhenNoCanary() {
        assertThat(director.direct(cluster(), "10001", "gray")).isNotEmpty();
    }

    /** 匿名(无 uid)仍返回节点,且不因缺 uid 崩溃。 */
    @Test
    void anonymousStillGetsEndpoints() {
        assertThat(director.direct(cluster(), null, null)).hasSize(3);
        assertThat(director.direct(List.of(), "10001", null)).isEmpty();
    }

    @Test
    void preferredRegionComesBeforeDisasterRecoveryRegions() {
        List<ServiceInstance> result = director.direct(List.of(
                broker("sg-1", "ap-sg", 10, 100),
                broker("jp-1", "ap-jp", 10, 100),
                broker("sg-2", "ap-sg", 10, 100)), "10001", null, "ap-sg");

        assertThat(result.get(0).getMetadata().get("region")).isEqualTo("ap-sg");
        assertThat(result.get(1).getMetadata().get("region")).isEqualTo("ap-sg");
        assertThat(result.get(2).getMetadata().get("region")).isEqualTo("ap-jp");
    }

    @Test
    void saturatedBrokerIsExcludedButAllSaturatedStillFailOpen() {
        ServiceInstance saturated = broker("sg-full", "ap-sg", 90, 100);
        ServiceInstance available = broker("sg-ok", "ap-sg", 89, 100);
        assertThat(director.direct(List.of(saturated, available), "10001", null, "ap-sg"))
                .extracting(instance -> instance.getMetadata().get("brokerId"))
                .containsExactly("sg-ok");

        assertThat(director.direct(List.of(saturated), "10001", null, "ap-sg")).containsExactly(saturated);
    }
}
