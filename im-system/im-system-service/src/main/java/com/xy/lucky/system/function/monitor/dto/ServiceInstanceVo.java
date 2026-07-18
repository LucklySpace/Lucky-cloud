package com.xy.lucky.system.function.monitor.dto;

import java.util.Map;

/**
 * 注册中心中的单个服务实例（节点）。
 * <p>
 * {@code status}：健康探测结果 —— UP(探测存活) / DOWN(探测明确不健康) / UNKNOWN(已注册但未探测到，如网络不通或无健康端点)。
 * {@code connections}：实时长连接数，仅 im-connect 长连接节点有值，其余服务为 {@code null}。
 */
public record ServiceInstanceVo(
        String host,
        int port,
        boolean secure,
        String status,
        Integer connections,
        boolean enabled,
        double weight,
        String clusterName,
        boolean ephemeral,
        Map<String, String> metadata
) {
}
