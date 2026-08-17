package com.xy.lucky.auth.service.impl;

import com.xy.lucky.core.connect.ConnectEndpointSelector;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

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
 * <p><b>算法收敛</b>:定向算法（会合哈希 + 泳道/区域/容量门控）已抽到 {@link ConnectEndpointSelector}，
 * 供登录侧与 im-message 下行侧共用同一份实现，保证「定向到的节点」与「预测所在的节点」逐位一致。
 * 本类仅提供 {@link ServiceInstance} → 属性的适配。
 *
 * <p><b>灰度对齐</b>:带 {@code gray-version} 元数据的金丝雀节点仅对同标签用户可见,普通用户不会被定向到
 * 金丝雀长连接节点。返回列表按 HRW 分数<b>确定性降序</b>:首选在前,其余为故障转移候选;{@code priority}
 * 字段由调用方按序回填。匿名/无 uid 时退化为随机策略(仅此时引入随机)。
 */
@Component
public class ConnectEndpointDirector {

    /**
     * {@link ServiceInstance} → 定向属性的适配：broker/host/port/region/gray 取自 Nacos 元数据；
     * 连接数按 {@code connection_count} 优先、{@code connection} 兜底解析（负载由调用方 enrich 注入）。
     */
    private static final ConnectEndpointSelector.NodeAttributes<ServiceInstance> ATTRIBUTES =
            new ConnectEndpointSelector.NodeAttributes<>() {
                @Override
                public String brokerId(ServiceInstance node) {
                    return node.getMetadata().get(NacosMetadataConstants.BROKER_ID);
                }

                @Override
                public String host(ServiceInstance node) {
                    return node.getHost();
                }

                @Override
                public int port(ServiceInstance node) {
                    return node.getPort();
                }

                @Override
                public String region(ServiceInstance node) {
                    return node.getMetadata().get(NacosMetadataConstants.REGION);
                }

                @Override
                public String grayVersion(ServiceInstance node) {
                    return node.getMetadata().get(ConnectEndpointSelector.GRAY_VERSION_KEY);
                }

                @Override
                public long connectionCount(ServiceInstance node) {
                    Map<String, String> metadata = node.getMetadata();
                    return parseLong(metadata.get(NacosMetadataConstants.CONNECTION_COUNT),
                            parseLong(metadata.get(NacosMetadataConstants.CONNECTION), 0L));
                }

                @Override
                public long maxConnections(ServiceInstance node) {
                    return parseLong(node.getMetadata().get(NacosMetadataConstants.MAX_CONNECTIONS), 0L);
                }
            };

    /**
     * 按用户定向排序:HRW 首选在前,follow 为故障转移候选。
     *
     * @param instances im-connect 全部实例(来自服务发现,含元数据)
     * @param userId    登录用户;为空时退化为随机策略
     * @param grayTag   当前请求的灰度标签(无则 null,只见稳定节点)
     * @return 至多 {@link ConnectEndpointSelector#MAX_ENDPOINTS} 个实例,顺序即优先级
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
        return ConnectEndpointSelector.direct(instances, ATTRIBUTES, userId, grayTag, preferredRegion);
    }

    private static long parseLong(String value, long fallback) {
        try {
            return StringUtils.hasText(value) ? Long.parseLong(value) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
