package com.xy.lucky.message.routing;

import com.xy.lucky.core.connect.ConnectEndpointSelector;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 下行路由的连接节点快照:周期性从服务发现 + {@code im:connect:load:*} 负载快照组装 im-connect 的
 * 可选节点视图，供 HRW 预测使用(稳态下每条消息本地算 HRW、<b>零 Redis 路由读</b>)。
 *
 * <h3>为什么与登录侧口径必须一致</h3>
 * 登录侧 {@code im-auth} 把用户定向到某节点用的是「WS 可用实例 + {@code im:connect:load} 负载 enrich +
 * 泳道/区域/容量门控」。本快照<b>严格镜像</b>该采集口径({@link #loadSnapshot})，两侧再复用同一
 * {@link ConnectEndpointSelector}，才能让「定向到的节点」与「预测所在的节点」逐位一致。任何口径漂移都
 * 会降低命中率——影子对账即为量化它而生。
 *
 * <h3>读放大边界</h3>
 * 刷新是<b>按 broker 的周期性</b>读(一次 {@code getInstances} + 一次 {@code MGET im:connect:load:*})，
 * 与在线用户数无关，绝不随消息量放大;每条消息只做纯 CPU 的 HRW，无 IO。
 *
 * <p>仅当影子对账或快路径开启时装配(见 {@link HrwRoutingProperties})；都关时不装配、不刷新、零开销。
 */
@Slf4j
@Component
@ConditionalOnExpression(
        "${lucky.im.message.routing.hrw.shadow-enabled:false} or ${lucky.im.message.routing.hrw.fast-path-enabled:false}")
public class ConnectNodeRegistry {

    /** {@link ConnectNode} → 定向属性适配(record 直投)。 */
    static final ConnectEndpointSelector.NodeAttributes<ConnectNode> ATTRIBUTES =
            new ConnectEndpointSelector.NodeAttributes<>() {
                public String brokerId(ConnectNode n) {
                    return n.brokerId();
                }

                public String host(ConnectNode n) {
                    return n.host();
                }

                public int port(ConnectNode n) {
                    return n.port();
                }

                public String region(ConnectNode n) {
                    return n.region();
                }

                public String grayVersion(ConnectNode n) {
                    return n.grayVersion();
                }

                public long connectionCount(ConnectNode n) {
                    return n.connectionCount();
                }

                public long maxConnections(ConnectNode n) {
                    return n.maxConnections();
                }
            };

    private final DiscoveryClient discoveryClient;
    private final StringRedisTemplate redisTemplate;
    private final HrwRoutingProperties properties;

    /** 当前节点快照(刷新线程写、路由线程读)。 */
    private volatile List<ConnectNode> snapshot = List.of();
    private ScheduledExecutorService scheduler;

    public ConnectNodeRegistry(DiscoveryClient discoveryClient,
                               StringRedisTemplate redisTemplate,
                               HrwRoutingProperties properties) {
        this.discoveryClient = discoveryClient;
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @PostConstruct
    void start() {
        scheduler = Executors.newSingleThreadScheduledExecutor(namedDaemon("hrw-connect-node-registry"));
        long interval = Math.max(1000L, properties.getRefreshIntervalMs());
        // 首刷立即执行(失败留空快照，下轮重试)，之后固定间隔刷新
        scheduler.scheduleWithFixedDelay(this::refreshSafely, 0L, interval, TimeUnit.MILLISECONDS);
        log.info("HRW 连接节点快照已启用: event=hrw.registry action=start connectServiceId={} refreshIntervalMs={} shadow={} fastPath={}",
                properties.getConnectServiceId(), interval, properties.isShadowEnabled(), properties.isFastPathEnabled());
    }

    @PreDestroy
    void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    /** 当前快照(不可变引用)。 */
    public List<ConnectNode> snapshot() {
        return snapshot;
    }

    /** 快照节点数——影子对账用它区分「无预测(快照空)」与「预测失配」。 */
    public int snapshotSize() {
        return snapshot.size();
    }

    /**
     * HRW 预测该用户的首选 broker(无可用节点返回 {@code null})。纯 CPU、零 IO。
     *
     * <p>{@code grayTag/preferredRegion} 传 null:im-message 无从得知收件人<b>登录时</b>的泳道/区域，
     * 单区域无金丝雀时这与登录定向等价，多区域/金丝雀期则可能失配(由回退兜底)。
     */
    public String preferredBrokerId(String userId) {
        return ConnectEndpointSelector.preferredBrokerId(snapshot, ATTRIBUTES, userId, null, null);
    }

    /** 立即刷新一次快照(供启动首刷与测试调用)。 */
    public void refreshNow() {
        snapshot = loadSnapshot();
    }

    private void refreshSafely() {
        try {
            refreshNow();
        } catch (Exception e) {
            // 单次刷新失败不影响下轮;保留旧快照(旧节点视图仍近似有效，好过清空)
            log.warn("HRW 连接节点快照刷新失败，保留上一份: event=hrw.registry action=refresh status=degraded reason={}",
                    e.getMessage());
        }
    }

    /**
     * 组装节点快照。<b>镜像 im-auth 的采集口径</b>:
     * <ol>
     *   <li>{@code getInstances(im-connect)} → 仅保留 {@code netty==ws} 且 publicWsEndpoint 合法的实例;</li>
     *   <li>批量读 {@code im:connect:load:<brokerId>}(格式 {@code connections:capacity})注入连接数/容量;</li>
     *   <li>投影为 {@link ConnectNode}。</li>
     * </ol>
     */
    List<ConnectNode> loadSnapshot() {
        List<ServiceInstance> instances = discoveryClient.getInstances(properties.getConnectServiceId());
        if (instances == null || instances.isEmpty()) {
            return List.of();
        }
        List<ServiceInstance> eligible = new ArrayList<>(instances.size());
        for (ServiceInstance instance : instances) {
            Map<String, String> metadata = instance.getMetadata();
            if (metadata == null) {
                continue;
            }
            if (!"ws".equalsIgnoreCase(metadata.get(NacosMetadataConstants.NETTY))) {
                continue;
            }
            if (!isValidPublicWsEndpoint(metadata.get(NacosMetadataConstants.PUBLIC_WS_ENDPOINT))) {
                continue;
            }
            eligible.add(instance);
        }
        if (eligible.isEmpty()) {
            return List.of();
        }
        Map<String, String> loadByBroker = readLoadSnapshot(eligible);
        List<ConnectNode> nodes = new ArrayList<>(eligible.size());
        for (ServiceInstance instance : eligible) {
            Map<String, String> metadata = instance.getMetadata();
            String brokerId = metadata.get(NacosMetadataConstants.BROKER_ID);
            long[] load = parseLoad(loadByBroker.get(brokerId));
            nodes.add(new ConnectNode(
                    brokerId,
                    instance.getHost(),
                    instance.getPort(),
                    metadata.get(NacosMetadataConstants.REGION),
                    metadata.get(ConnectEndpointSelector.GRAY_VERSION_KEY),
                    load[0],
                    load[1]));
        }
        return nodes;
    }

    /** 批量读连接负载快照({@code im:connect:load:<brokerId>} = {@code connections:capacity})。镜像 im-auth。 */
    private Map<String, String> readLoadSnapshot(List<ServiceInstance> instances) {
        LinkedHashMap<String, String> keysByBroker = new LinkedHashMap<>();
        for (ServiceInstance instance : instances) {
            String brokerId = instance.getMetadata().get(NacosMetadataConstants.BROKER_ID);
            if (StringUtils.hasText(brokerId)) {
                keysByBroker.putIfAbsent(brokerId, NacosMetadataConstants.CONNECT_LOAD_KEY_PREFIX + brokerId);
            }
        }
        if (keysByBroker.isEmpty()) {
            return Map.of();
        }
        try {
            List<String> brokers = new ArrayList<>(keysByBroker.keySet());
            List<String> values = redisTemplate.opsForValue().multiGet(new ArrayList<>(keysByBroker.values()));
            Map<String, String> loads = new java.util.HashMap<>();
            int count = values == null ? 0 : values.size();
            for (int i = 0; i < Math.min(brokers.size(), count); i++) {
                if (StringUtils.hasText(values.get(i))) {
                    loads.put(brokers.get(i), values.get(i));
                }
            }
            return loads;
        } catch (Exception ex) {
            // 负载读失败:退化为无容量门控(与门控 fail-open 一致)，仍可 HRW 预测
            log.warn("读取 Connect 负载快照失败，本轮不做容量门控: event=hrw.registry action=load status=degraded reason={}",
                    ex.getMessage());
            return Map.of();
        }
    }

    /** 解析 {@code connections:capacity};缺失或畸形返回 {@code {0,0}}(=不做容量门控)。 */
    private static long[] parseLoad(String snapshot) {
        if (!StringUtils.hasText(snapshot)) {
            return new long[]{0L, 0L};
        }
        String[] parts = snapshot.split(":", 2);
        if (parts.length != 2) {
            return new long[]{0L, 0L};
        }
        return new long[]{parseLong(parts[0]), parseLong(parts[1])};
    }

    private static long parseLong(String value) {
        try {
            return StringUtils.hasText(value) ? Long.parseLong(value.trim()) : 0L;
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    /** 与 im-auth 同口径:ws/wss、有 host、无 userinfo/query/fragment。 */
    private static boolean isValidPublicWsEndpoint(String endpoint) {
        if (!StringUtils.hasText(endpoint)) {
            return false;
        }
        try {
            URI uri = URI.create(endpoint.trim());
            return ("ws".equalsIgnoreCase(uri.getScheme()) || "wss".equalsIgnoreCase(uri.getScheme()))
                    && StringUtils.hasText(uri.getHost())
                    && uri.getUserInfo() == null
                    && uri.getRawQuery() == null
                    && uri.getFragment() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static ThreadFactory namedDaemon(String name) {
        AtomicInteger seq = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, name + "-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
