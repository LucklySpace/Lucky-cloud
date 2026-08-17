package com.xy.lucky.core.connect;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 共享定向选择器的核心性质:确定性(同 uid 恒得同序)、哈希均匀、节点变更仅局部迁移、泳道隔离、
 * 区域优先、过载门控 fail-open、匿名随机、首选 brokerId 与分组键一致。
 *
 * <p>这些性质是 im-auth 登录定向与 im-message 下行预测「source-identical」的地基:两侧只要喂入
 * 相同节点视图并复用本选择器,即得逐位一致的首选节点。
 */
class ConnectEndpointSelectorTest {

    /** 测试用连接节点(独立于 spring-cloud ServiceInstance,本模块无该依赖)。 */
    private record Node(String brokerId, String host, int port, String region,
                        String gray, long connections, long capacity) {
    }

    private static final ConnectEndpointSelector.NodeAttributes<Node> ATTR =
            new ConnectEndpointSelector.NodeAttributes<>() {
                public String brokerId(Node n) {
                    return n.brokerId();
                }

                public String host(Node n) {
                    return n.host();
                }

                public int port(Node n) {
                    return n.port();
                }

                public String region(Node n) {
                    return n.region();
                }

                public String grayVersion(Node n) {
                    return n.gray();
                }

                public long connectionCount(Node n) {
                    return n.connections();
                }

                public long maxConnections(Node n) {
                    return n.capacity();
                }
            };

    private static Node node(String brokerId, String host) {
        return new Node(brokerId, host, 19000, null, null, 0, 0);
    }

    private List<Node> cluster() {
        return List.of(node("b1", "10.0.0.1"), node("b2", "10.0.0.2"), node("b3", "10.0.0.3"));
    }

    private static List<Node> direct(List<Node> nodes, String uid, String gray, String region) {
        return ConnectEndpointSelector.direct(nodes, ATTR, uid, gray, region);
    }

    @Test
    void sameUserAlwaysGetsSamePreferredBroker() {
        List<Node> first = direct(cluster(), "10001", null, null);
        for (int i = 0; i < 20; i++) {
            assertThat(direct(cluster(), "10001", null, null)).isEqualTo(first);
        }
        assertThat(first).hasSize(3);
    }

    @Test
    void usersSpreadAcrossBrokers() {
        Map<String, Integer> hits = new HashMap<>();
        for (int u = 0; u < 1000; u++) {
            hits.merge(direct(cluster(), "user-" + u, null, null).get(0).brokerId(), 1, Integer::sum);
        }
        assertThat(hits).hasSize(3);
        hits.values().forEach(count -> assertThat(count).isBetween(200, 500));
    }

    @Test
    void removingOtherBrokerKeepsPreferredStable() {
        List<Node> all = cluster();
        for (int u = 0; u < 200; u++) {
            String uid = "user-" + u;
            String preferred = direct(all, uid, null, null).get(0).brokerId();
            String toRemove = preferred.equals("b1") ? "b2" : "b1";
            List<Node> shrunk = all.stream().filter(n -> !n.brokerId().equals(toRemove)).toList();
            assertThat(direct(shrunk, uid, null, null).get(0).brokerId())
                    .as("uid=%s 首选未被摘除,定向必须不变", uid)
                    .isEqualTo(preferred);
        }
    }

    @Test
    void preferredBrokerIdMatchesTopOfDirect() {
        for (int u = 0; u < 200; u++) {
            String uid = "user-" + u;
            String top = direct(cluster(), uid, null, null).get(0).brokerId();
            String preferred = ConnectEndpointSelector.preferredBrokerId(cluster(), ATTR, uid, null, null);
            assertThat(preferred).isEqualTo(top);
        }
    }

    @Test
    void grayLaneIsolation() {
        List<Node> mixed = List.of(
                node("b1", "10.0.0.1"),
                node("b2", "10.0.0.2"),
                new Node("bg", "10.0.0.9", 19000, null, "gray", 0, 0));

        List<Node> grayResult = direct(mixed, "10001", "gray", null);
        assertThat(grayResult).hasSize(1);
        assertThat(grayResult.get(0).brokerId()).isEqualTo("bg");

        direct(mixed, "10001", null, null).forEach(n -> assertThat(n.gray()).isNull());
    }

    @Test
    void grayFallsBackToStableWhenNoCanary() {
        assertThat(direct(cluster(), "10001", "gray", null)).isNotEmpty();
    }

    @Test
    void anonymousStillGetsEndpointsAndEmptyIsEmpty() {
        assertThat(direct(cluster(), null, null, null)).hasSize(3);
        assertThat(direct(List.of(), "10001", null, null)).isEmpty();
        assertThat(ConnectEndpointSelector.preferredBrokerId(List.of(), ATTR, "10001", null, null)).isNull();
    }

    @Test
    void preferredRegionComesBeforeDisasterRecoveryRegions() {
        List<Node> result = direct(List.of(
                new Node("sg-1", "sg-1.internal", 19000, "ap-sg", null, 10, 100),
                new Node("jp-1", "jp-1.internal", 19000, "ap-jp", null, 10, 100),
                new Node("sg-2", "sg-2.internal", 19000, "ap-sg", null, 10, 100)), "10001", null, "ap-sg");

        assertThat(result.get(0).region()).isEqualTo("ap-sg");
        assertThat(result.get(1).region()).isEqualTo("ap-sg");
        assertThat(result.get(2).region()).isEqualTo("ap-jp");
    }

    @Test
    void saturatedBrokerIsExcludedButAllSaturatedFailsOpen() {
        Node saturated = new Node("sg-full", "sg-full.internal", 19000, "ap-sg", null, 90, 100);
        Node available = new Node("sg-ok", "sg-ok.internal", 19000, "ap-sg", null, 89, 100);
        assertThat(direct(List.of(saturated, available), "10001", null, "ap-sg"))
                .extracting(Node::brokerId)
                .containsExactly("sg-ok");

        assertThat(direct(List.of(saturated), "10001", null, "ap-sg")).containsExactly(saturated);
    }

    @Test
    void perBrokerRepresentativeIsDeterministicSmallestHostPort() {
        // 同 broker 多端口注册,选 host:port 最小者作代表(确定性)
        Node high = new Node("b1", "10.0.0.9", 19000, null, null, 0, 0);
        Node low = new Node("b1", "10.0.0.1", 19000, null, null, 0, 0);
        assertThat(direct(List.of(high, low), "10001", null, null))
                .hasSize(1)
                .first().extracting(Node::host).isEqualTo("10.0.0.1");
    }
}
