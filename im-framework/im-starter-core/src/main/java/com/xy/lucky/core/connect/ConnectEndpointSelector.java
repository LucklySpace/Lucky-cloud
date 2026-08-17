package com.xy.lucky.core.connect;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 长连接端点定向的<b>唯一权威实现</b>（会合哈希 / Rendezvous·HRW）。
 *
 * <p><b>为什么要单一实现</b>：登录侧 {@code im-auth} 用它把用户定向到某个 im-connect 节点；下行侧
 * {@code im-message} 用它<b>预测</b>用户当前所在节点，从而免读 Redis 路由({@code im:user:{uid}})。二者
 * 必须运行逐位一致的选择逻辑（source-identical），否则预测命中率下降。把定向算法收敛到本类，两侧
 * 通过 {@link NodeAttributes} 适配各自的实例模型（{@code ServiceInstance} / 本地缓存），复用同一份
 * 会合哈希与门控，杜绝算法漂移。
 *
 * <p><b>纯函数、零 IO、无 Spring 依赖</b>：给定<b>相同节点视图</b>则同 uid 恒得同序。节点集变化仅
 * ~1/N 用户换首选（远优于取模全量重排）。容量/负载不进入 HRW 分数、只做过载门控，避免连接数抖动
 * 引发大规模路由重排。
 *
 * <p><b>选择流水线</b>（与既有登录定向严格同序）：
 * <ol>
 *   <li>泳道隔离 {@link #filterByLane}：带 {@code grayTag} 只见同标签金丝雀节点（缺则回退稳定）；
 *       无标签则剔除金丝雀节点。</li>
 *   <li>过载门控 {@link #excludeSaturated}：利用率 ≥ 90% 的节点摘除；若全部繁忙则保留原表（可用优先）。</li>
 *   <li>每 broker 取确定性代表（{@code host:port} 最小），避免同 broker 多端口注册重复计分。</li>
 *   <li>排序：区域优先（首选区域在前，其它区域灾备），再按 {@link #rendezvousScore} 降序。</li>
 *   <li>截断至 {@link #MAX_ENDPOINTS}。无 uid（匿名）退化为随机打乱——仅此时引入随机。</li>
 * </ol>
 */
public final class ConnectEndpointSelector {

    /** 返回端点数上限：1 个首选 + 2 个故障转移候选。 */
    public static final int MAX_ENDPOINTS = 3;

    /** 灰度泳道元数据键（与网关 {@code GrayServiceInstanceListSupplier} 同语义）。 */
    public static final String GRAY_VERSION_KEY = "gray-version";

    /** 过载门控阈值：利用率达到该值即视为繁忙并摘除。 */
    private static final double SATURATION_THRESHOLD = 0.90D;

    private ConnectEndpointSelector() {
    }

    /**
     * 节点属性适配器：把调用方各自的实例模型投影为定向所需的字段，使定向逻辑与承载类型解耦。
     *
     * <p>实现须对缺失字段返回空/0 而非抛异常（元数据可能不全）。
     *
     * @param <T> 调用方的连接实例类型（如 {@code ServiceInstance} 或本地缓存模型）
     */
    public interface NodeAttributes<T> {

        /** 节点 broker 标识（= im-message 下行 routingKey / 队列名 / Kafka topic 后缀）。缺失返回 null。 */
        String brokerId(T node);

        /** 主机（仅用于同 broker 多实例的确定性去重与 broker 兜底键）。 */
        String host(T node);

        /** 端口（仅用于同 broker 多实例的确定性去重）。 */
        int port(T node);

        /** 区域标识（用于区域优先排序）。缺失返回 null。 */
        String region(T node);

        /** 灰度泳道标签（用于泳道隔离）。非金丝雀节点返回 null/空。 */
        String grayVersion(T node);

        /** 已解析的当前连接数（含各调用方的字段兜底口径）；未知返回 &le;0。 */
        long connectionCount(T node);

        /** 容量上限；未知或 &le;0 表示<b>不</b>对该节点做容量门控。 */
        long maxConnections(T node);
    }

    /**
     * 按用户定向排序：HRW 首选在前，其余为故障转移候选。给定相同节点视图，同 uid 恒得同序。
     *
     * @param instances       全部候选实例（来自服务发现，含元数据/负载）
     * @param attr            实例属性适配器
     * @param userId          目标用户；为空时退化为随机打乱
     * @param grayTag         灰度标签（无则 null，只见稳定节点）
     * @param preferredRegion 首选区域（无则 null，不做区域优先）
     * @return 至多 {@link #MAX_ENDPOINTS} 个实例，顺序即优先级
     */
    public static <T> List<T> direct(List<T> instances, NodeAttributes<T> attr,
                                     String userId, String grayTag, String preferredRegion) {
        if (instances == null || instances.isEmpty()) {
            return List.of();
        }
        // 泳道隔离 → 过载门控
        List<T> lane = excludeSaturated(filterByLane(instances, attr, grayTag), attr);
        // 每个 broker 取一个确定性代表（host:port 最小），避免同 broker 多端口注册重复计分。
        // 排序在后，故 Map 迭代序不影响结果；合并语义与既有 Collectors.toMap(...,(a,b)->min) 一致。
        Map<String, T> byBroker = new LinkedHashMap<>();
        for (T node : lane) {
            byBroker.merge(brokerKey(node, attr), node,
                    (a, b) -> hostPortKey(a, attr).compareTo(hostPortKey(b, attr)) <= 0 ? a : b);
        }

        if (!hasText(userId)) {
            // 匿名：保持原「随机打乱」策略，避免所有匿名端点固定打到同一节点
            List<T> shuffled = new ArrayList<>(byBroker.values());
            Collections.shuffle(shuffled, ThreadLocalRandom.current());
            return shuffled.stream().limit(MAX_ENDPOINTS).toList();
        }

        return byBroker.entrySet().stream()
                .sorted(Comparator
                        .comparingInt((Map.Entry<String, T> e) ->
                                regionRank(e.getValue(), attr, preferredRegion))
                        .thenComparing(Comparator.comparingLong(
                                (Map.Entry<String, T> e) ->
                                        rendezvousScore(userId, e.getKey())).reversed()))
                .limit(MAX_ENDPOINTS)
                .map(Map.Entry::getValue)
                .toList();
    }

    /**
     * 首选节点的 brokerId（无可用节点时返回 {@code null}）。下行侧只需 top brokerId 即可直投其 broker 队列。
     *
     * <p>返回的是 broker 键（{@link #brokerKey}）：有 brokerId 元数据用之，否则用 host 兜底——与
     * {@link #direct} 的分组键一致。
     */
    public static <T> String preferredBrokerId(List<T> instances, NodeAttributes<T> attr,
                                               String userId, String grayTag, String preferredRegion) {
        List<T> ordered = direct(instances, attr, userId, grayTag, preferredRegion);
        return ordered.isEmpty() ? null : brokerKey(ordered.get(0), attr);
    }

    private static <T> int regionRank(T node, NodeAttributes<T> attr, String preferredRegion) {
        return hasText(preferredRegion) && preferredRegion.equalsIgnoreCase(attr.region(node)) ? 0 : 1;
    }

    /**
     * 摘除利用率 ≥ 90% 的节点；若全部繁忙则保留原列表（可用优先，绝不因门控把服务打空）。
     * 只做过载门控而不把瞬时负载混入 HRW 分数，避免连接数波动导致大规模路由抖动。
     */
    private static <T> List<T> excludeSaturated(List<T> instances, NodeAttributes<T> attr) {
        List<T> available = instances.stream()
                .filter(node -> utilization(node, attr) < SATURATION_THRESHOLD)
                .toList();
        return available.isEmpty() ? instances : available;
    }

    private static <T> double utilization(T node, NodeAttributes<T> attr) {
        long connections = Math.max(0L, attr.connectionCount(node));
        long capacity = attr.maxConnections(node);
        return capacity > 0 ? Math.max(0D, (double) connections / capacity) : 0D;
    }

    private static <T> List<T> filterByLane(List<T> instances, NodeAttributes<T> attr, String grayTag) {
        if (hasText(grayTag)) {
            List<T> gray = instances.stream()
                    .filter(node -> grayTag.equals(attr.grayVersion(node)))
                    .toList();
            if (!gray.isEmpty()) {
                return gray;
            }
            // 无同标签金丝雀节点 → 回退稳定（与网关 supplier 一致：灰度永不打断服务）
        }
        List<T> stable = instances.stream()
                .filter(node -> !hasText(attr.grayVersion(node)))
                .toList();
        return stable.isEmpty() ? instances : stable;
    }

    private static <T> String brokerKey(T node, NodeAttributes<T> attr) {
        String brokerId = attr.brokerId(node);
        return hasText(brokerId) ? brokerId : attr.host(node);
    }

    private static <T> String hostPortKey(T node, NodeAttributes<T> attr) {
        return attr.host(node) + ":" + attr.port(node);
    }

    /**
     * HRW 分数：MD5(uid + "#" + brokerId) 取前 8 字节为 long。MD5 在此仅作均匀散列（非安全用途），
     * 且跨 JVM/重启稳定 —— 不能用 {@code String.hashCode}（分布差）或含进程随机因素的哈希。
     */
    public static long rendezvousScore(String userId, String brokerId) {
        byte[] digest = md5().digest((userId + "#" + brokerId).getBytes(StandardCharsets.UTF_8));
        long score = 0L;
        for (int i = 0; i < 8; i++) {
            score = (score << 8) | (digest[i] & 0xFFL);
        }
        return score;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static MessageDigest md5() {
        try {
            return MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            // JVM 必带 MD5，不可达
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }
}
