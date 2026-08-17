package com.xy.lucky.message.routing;

import com.xy.lucky.core.connect.ConnectEndpointSelector;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 连接节点快照:镜像 im-auth 采集口径(WS 过滤 + 负载 enrich)、HRW 预测确定性、容量门控、失败降级，
 * 以及与登录侧 {@code ServiceInstance} 适配「source-identical」的强断言。
 */
class ConnectNodeRegistryTest {

    /** 登录侧 {@code ServiceInstance} 适配器(复刻 im-auth ConnectEndpointDirector 的 ATTRIBUTES)。 */
    private static final ConnectEndpointSelector.NodeAttributes<ServiceInstance> SI_ATTR =
            new ConnectEndpointSelector.NodeAttributes<>() {
                public String brokerId(ServiceInstance i) {
                    return i.getMetadata().get(NacosMetadataConstants.BROKER_ID);
                }

                public String host(ServiceInstance i) {
                    return i.getHost();
                }

                public int port(ServiceInstance i) {
                    return i.getPort();
                }

                public String region(ServiceInstance i) {
                    return i.getMetadata().get(NacosMetadataConstants.REGION);
                }

                public String grayVersion(ServiceInstance i) {
                    return i.getMetadata().get(ConnectEndpointSelector.GRAY_VERSION_KEY);
                }

                public long connectionCount(ServiceInstance i) {
                    String v = i.getMetadata().getOrDefault(NacosMetadataConstants.CONNECTION_COUNT,
                            i.getMetadata().get(NacosMetadataConstants.CONNECTION));
                    return v == null ? 0L : Long.parseLong(v);
                }

                public long maxConnections(ServiceInstance i) {
                    String v = i.getMetadata().get(NacosMetadataConstants.MAX_CONNECTIONS);
                    return v == null ? 0L : Long.parseLong(v);
                }
            };

    private static ServiceInstance wsInstance(String brokerId, String host, int port,
                                              String region, String gray) {
        Map<String, String> md = new HashMap<>();
        md.put(NacosMetadataConstants.NETTY, "ws");
        md.put(NacosMetadataConstants.PUBLIC_WS_ENDPOINT, "wss://" + host + ":" + port);
        md.put(NacosMetadataConstants.BROKER_ID, brokerId);
        if (region != null) {
            md.put(NacosMetadataConstants.REGION, region);
        }
        if (gray != null) {
            md.put(ConnectEndpointSelector.GRAY_VERSION_KEY, gray);
        }
        return new DefaultServiceInstance(brokerId + ":" + port, "im-connect", host, port, true, md);
    }

    @SuppressWarnings("unchecked")
    private ConnectNodeRegistry registry(List<ServiceInstance> instances, Map<String, String> load) {
        DiscoveryClient discovery = mock(DiscoveryClient.class);
        when(discovery.getInstances("im-connect")).thenReturn(instances);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        // 按 registry 组织的 key 顺序返回值:key = im:connect:load:<brokerId>
        when(ops.multiGet(anyList())).thenAnswer(inv -> {
            List<String> keys = inv.getArgument(0);
            return keys.stream()
                    .map(k -> load.get(k.substring(NacosMetadataConstants.CONNECT_LOAD_KEY_PREFIX.length())))
                    .toList();
        });
        HrwRoutingProperties props = new HrwRoutingProperties();
        props.setShadowEnabled(true);
        ConnectNodeRegistry registry = new ConnectNodeRegistry(discovery, redis, props);
        registry.refreshNow();
        return registry;
    }

    @Test
    void filtersNonWsAndInvalidEndpointInstances() {
        Map<String, String> tcpOnly = new HashMap<>();
        tcpOnly.put(NacosMetadataConstants.NETTY, "tcp");
        tcpOnly.put(NacosMetadataConstants.BROKER_ID, "b-tcp");
        Map<String, String> badEndpoint = new HashMap<>();
        badEndpoint.put(NacosMetadataConstants.NETTY, "ws");
        badEndpoint.put(NacosMetadataConstants.PUBLIC_WS_ENDPOINT, "http://not-ws");
        badEndpoint.put(NacosMetadataConstants.BROKER_ID, "b-bad");

        List<ServiceInstance> instances = List.of(
                new DefaultServiceInstance("t", "im-connect", "10.0.0.9", 9000, false, tcpOnly),
                new DefaultServiceInstance("e", "im-connect", "10.0.0.8", 8000, false, badEndpoint),
                wsInstance("b1", "10.0.0.1", 19000, null, null));

        ConnectNodeRegistry registry = registry(instances, Map.of());
        assertThat(registry.snapshot()).extracting(ConnectNode::brokerId).containsExactly("b1");
    }

    @Test
    void enrichesLoadFromRedisSnapshot() {
        List<ServiceInstance> instances = List.of(
                wsInstance("b1", "10.0.0.1", 19000, null, null),
                wsInstance("b2", "10.0.0.2", 19000, null, null));
        ConnectNodeRegistry registry = registry(instances, Map.of("b1", "42:1000"));

        ConnectNode b1 = registry.snapshot().stream().filter(n -> n.brokerId().equals("b1")).findFirst().orElseThrow();
        assertThat(b1.connectionCount()).isEqualTo(42L);
        assertThat(b1.maxConnections()).isEqualTo(1000L);
        ConnectNode b2 = registry.snapshot().stream().filter(n -> n.brokerId().equals("b2")).findFirst().orElseThrow();
        assertThat(b2.connectionCount()).isZero();
        assertThat(b2.maxConnections()).isZero();
    }

    @Test
    void predictionIsDeterministicAndMatchesSelectorTop() {
        List<ServiceInstance> instances = List.of(
                wsInstance("b1", "10.0.0.1", 19000, null, null),
                wsInstance("b2", "10.0.0.2", 19000, null, null),
                wsInstance("b3", "10.0.0.3", 19000, null, null));
        ConnectNodeRegistry registry = registry(instances, Map.of());

        for (int u = 0; u < 200; u++) {
            String uid = "user-" + u;
            String first = registry.preferredBrokerId(uid);
            assertThat(registry.preferredBrokerId(uid)).isEqualTo(first);
            String selectorTop = ConnectEndpointSelector
                    .preferredBrokerId(registry.snapshot(), ConnectNodeRegistry.ATTRIBUTES, uid, null, null);
            assertThat(first).isEqualTo(selectorTop);
        }
    }

    /**
     * source-identical:同一逻辑集群下,登录侧 {@code ServiceInstance} 视图与下行侧 {@code ConnectNode} 视图
     * 经<b>同一选择器</b>得到<b>逐位一致</b>的首选 broker。这是 HRW-first 命中率的地基。
     */
    @Test
    void parityWithLoginSideServiceInstanceSelection() {
        List<ServiceInstance> instances = List.of(
                wsInstance("b1", "10.0.0.1", 19000, null, null),
                wsInstance("b2", "10.0.0.2", 19000, null, null),
                wsInstance("b3", "10.0.0.3", 19000, null, null),
                wsInstance("b4", "10.0.0.4", 19000, null, null),
                wsInstance("b5", "10.0.0.5", 19000, null, null));
        ConnectNodeRegistry registry = registry(instances, Map.of());

        for (int u = 0; u < 500; u++) {
            String uid = "user-" + u;
            String loginSide = ConnectEndpointSelector.preferredBrokerId(instances, SI_ATTR, uid, null, null);
            String messageSide = registry.preferredBrokerId(uid);
            assertThat(messageSide)
                    .as("uid=%s 登录侧与下行侧首选必须一致", uid)
                    .isEqualTo(loginSide);
        }
    }

    @Test
    void saturatedBrokerExcludedViaLoadSnapshot() {
        List<ServiceInstance> instances = List.of(
                wsInstance("b1", "10.0.0.1", 19000, null, null),
                wsInstance("b2", "10.0.0.2", 19000, null, null));
        // b1 95% 饱和 → 无论 HRW 如何,预测都不该落 b1
        ConnectNodeRegistry registry = registry(instances, Map.of("b1", "95:100"));
        for (int u = 0; u < 200; u++) {
            assertThat(registry.preferredBrokerId("user-" + u)).isEqualTo("b2");
        }
    }

    @Test
    void emptyDiscoveryYieldsNoPrediction() {
        ConnectNodeRegistry registry = registry(List.of(), Map.of());
        assertThat(registry.snapshotSize()).isZero();
        assertThat(registry.preferredBrokerId("10001")).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisFailureFailsOpenWithoutCapacityGating() {
        DiscoveryClient discovery = mock(DiscoveryClient.class);
        when(discovery.getInstances("im-connect")).thenReturn(List.of(
                wsInstance("b1", "10.0.0.1", 19000, null, null),
                wsInstance("b2", "10.0.0.2", 19000, null, null)));
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.multiGet(anyList())).thenThrow(new RuntimeException("redis down"));

        HrwRoutingProperties props = new HrwRoutingProperties();
        ConnectNodeRegistry registry = new ConnectNodeRegistry(discovery, redis, props);
        registry.refreshNow();

        assertThat(registry.snapshotSize()).isEqualTo(2);
        assertThat(registry.preferredBrokerId("10001")).isIn("b1", "b2");
    }
}
