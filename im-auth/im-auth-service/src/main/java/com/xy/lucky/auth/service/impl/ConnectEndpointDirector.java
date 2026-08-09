package com.xy.lucky.auth.service.impl;

import com.xy.lucky.core.constants.NacosMetadataConstants;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 长连接端点定向器：同一用户稳定分配到同一 im-connect 节点（HRW / 会合哈希）。
 *
 * <p><b>为什么定向</b>:登录响应的端点列表此前「每 broker 随机取一 + 全局打乱」,同一用户两次登录可能拿到
 * 不同首选节点;而 im-message 下行按用户所在 broker 路由、网关 {@code NacosWebsocketClusterChooseRule}
 * 亲和也依赖既有绑定 —— 首连节点稳定能减小多端分散、断连迁移与路由抖动。
 *
 * <p><b>为什么是 HRW 而不是读 Redis 绑定</b>:{@code im:user:{uid}} 注册表由 im-connect 以另一套
 * Jackson(DefaultTyping.EVERYTHING)写入,跨序列化器读取脆弱(见 IMRegisterUser 的 loginTime 坑);
 * 且它是「连上之后」的事实,登录时可能尚无。HRW 对 (uid, brokerId) 求分取最大,<b>无状态、零 IO</b>:
 * 节点集不变则同 uid 恒得同节点;节点增减仅 ~1/N 用户换首选(远优于取模全量重排)。断线重连时网关仍按
 * Redis 绑定优先,与本定向互补:首连定向 → 绑定落库 → 重连回同节点,两层口径一致。
 *
 * <p><b>灰度对齐</b>:带 {@code gray-version} 元数据的金丝雀节点仅对同标签用户可见(与网关
 * {@code GrayServiceInstanceListSupplier} 同语义),普通用户不会被定向到金丝雀长连接节点。
 *
 * <p>返回列表按 HRW 分数<b>确定性降序</b>:首选在前,其余为故障转移候选;{@code priority} 字段
 * 由调用方按序回填,客户端按优先级依次尝试。匿名/无 uid 时退化为原随机策略(仅此时引入随机)。
 */
@Component
public class ConnectEndpointDirector {

    /** 返回给客户端的端点数上限:1 个首选 + 2 个故障转移候选。 */
    private static final int MAX_ENDPOINTS = 3;

    /**
     * 按用户定向排序:HRW 首选在前,follow 为故障转移候选。
     *
     * @param instances im-connect 全部实例(来自服务发现,含元数据)
     * @param userId    登录用户;为空时退化为随机策略
     * @param grayTag   当前请求的灰度标签(无则 null,只见稳定节点)
     * @return 至多 {@value #MAX_ENDPOINTS} 个实例,顺序即优先级
     */
    public List<ServiceInstance> direct(List<ServiceInstance> instances, String userId, String grayTag) {
        return direct(instances, userId, grayTag, null);
    }

    /**
     * 区域优先、容量保护、HRW 稳定定向。区域内无节点时自动使用其它区域作为灾备。
     */
    public List<ServiceInstance> direct(List<ServiceInstance> instances,
                                        String userId,
                                        String grayTag,
                                        String preferredRegion) {
        if (instances == null || instances.isEmpty()) {
            return List.of();
        }
        // 灰度泳道隔离:灰度用户只见同标签节点(缺则回退稳定),稳定用户剔除金丝雀节点
        List<ServiceInstance> lane = excludeSaturated(filterByLane(instances, grayTag));
        // 每个 broker 取一个代表实例(同 broker 多端口注册,任选其一即可,选择须确定性:取 host:port 最小)
        Map<String, ServiceInstance> byBroker = lane.stream().collect(Collectors.toMap(
                ConnectEndpointDirector::brokerKey,
                i -> i,
                (a, b) -> hostPortKey(a).compareTo(hostPortKey(b)) <= 0 ? a : b));

        if (!StringUtils.hasText(userId)) {
            // 匿名:保持原「随机打乱」策略,避免所有匿名端点固定打到同一节点
            List<ServiceInstance> shuffled = new java.util.ArrayList<>(byBroker.values());
            Collections.shuffle(shuffled, ThreadLocalRandom.current());
            return shuffled.stream().limit(MAX_ENDPOINTS).toList();
        }

        return byBroker.entrySet().stream()
                .sorted(Comparator
                        .comparingInt((Map.Entry<String, ServiceInstance> e) ->
                                regionRank(e.getValue(), preferredRegion))
                        .thenComparing(Comparator.comparingLong(
                                (Map.Entry<String, ServiceInstance> e) ->
                                        rendezvousScore(userId, e.getKey())).reversed()))
                .limit(MAX_ENDPOINTS)
                .map(Map.Entry::getValue)
                .toList();
    }

    private static int regionRank(ServiceInstance instance, String preferredRegion) {
        return StringUtils.hasText(preferredRegion)
                && preferredRegion.equalsIgnoreCase(instance.getMetadata().get(NacosMetadataConstants.REGION)) ? 0 : 1;
    }

    /**
     * 元数据提供连接数与容量时摘除已达 90% 的节点；若全部繁忙则保留原列表，确保服务可用。
     * 只做过载门控而不把瞬时负载混入 HRW 分数，避免连接数波动导致大规模路由抖动。
     */
    private static List<ServiceInstance> excludeSaturated(List<ServiceInstance> instances) {
        List<ServiceInstance> available = instances.stream()
                .filter(instance -> utilization(instance) < 0.90D)
                .toList();
        return available.isEmpty() ? instances : available;
    }

    private static double utilization(ServiceInstance instance) {
        Map<String, String> metadata = instance.getMetadata();
        long connections = parseLong(metadata.get(NacosMetadataConstants.CONNECTION_COUNT),
                parseLong(metadata.get(NacosMetadataConstants.CONNECTION), 0L));
        long capacity = parseLong(metadata.get(NacosMetadataConstants.MAX_CONNECTIONS), 0L);
        return capacity > 0 ? Math.max(0D, (double) connections / capacity) : 0D;
    }

    private static long parseLong(String value, long fallback) {
        try {
            return StringUtils.hasText(value) ? Long.parseLong(value) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static List<ServiceInstance> filterByLane(List<ServiceInstance> instances, String grayTag) {
        if (StringUtils.hasText(grayTag)) {
            List<ServiceInstance> gray = instances.stream()
                    .filter(i -> grayTag.equals(i.getMetadata().get("gray-version")))
                    .toList();
            if (!gray.isEmpty()) {
                return gray;
            }
            // 无同标签金丝雀节点 → 回退稳定(与网关 supplier 一致:灰度永不打断服务)
        }
        List<ServiceInstance> stable = instances.stream()
                .filter(i -> !StringUtils.hasText(i.getMetadata().get("gray-version")))
                .toList();
        return stable.isEmpty() ? instances : stable;
    }

    private static String brokerKey(ServiceInstance instance) {
        String brokerId = instance.getMetadata().get(NacosMetadataConstants.BROKER_ID);
        return StringUtils.hasText(brokerId) ? brokerId : instance.getHost();
    }

    private static String hostPortKey(ServiceInstance instance) {
        return instance.getHost() + ":" + instance.getPort();
    }

    /**
     * HRW 分数:MD5(uid + "#" + brokerId) 取前 8 字节为 long。MD5 在此仅作均匀散列(非安全用途),
     * 且跨 JVM/重启稳定 —— 不能用 {@code String.hashCode}(分布差)或含进程随机因素的哈希。
     */
    static long rendezvousScore(String userId, String brokerId) {
        byte[] digest = md5().digest((userId + "#" + brokerId).getBytes(StandardCharsets.UTF_8));
        long score = 0L;
        for (int i = 0; i < 8; i++) {
            score = (score << 8) | (digest[i] & 0xFFL);
        }
        return score;
    }

    private static MessageDigest md5() {
        try {
            return MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            // JVM 必带 MD5,不可达
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }
}
