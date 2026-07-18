package com.xy.lucky.system.function.monitor.dto;

/** 集群健康概览：服务数 / 实例总数 / 长连接节点数（im-connect 集群） / 实时长连接总数。 */
public record MonitorOverviewVo(
        int serviceCount,
        int instanceCount,
        int connectNodes,
        int connections
) {
}
