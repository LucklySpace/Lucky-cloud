package com.xy.lucky.system.function.monitor.dto;

import java.util.List;

/**
 * 一个服务及其在线实例列表。
 * <p>
 * {@code status}：服务级健康状态（存在存活实例即 UP，否则 DOWN）。
 * {@code connections}：该服务全部实例的实时长连接数之和，仅 im-connect 有意义，其余为 0。
 */
public record ServiceHealthVo(
        String service,
        int instanceCount,
        int connections,
        String status,
        List<ServiceInstanceVo> instances
) {
}
