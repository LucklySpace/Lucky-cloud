package com.xy.lucky.rpc.api.quartz.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.Serializable;
import java.util.Arrays;

/**
 * 路由策略枚举(REMOTE 任务在同一 appName 的多执行器实例间如何选点)。
 *
 * <p>对标 xxl-job 的路由策略:调度中心不自建地址簿,而是把选点交给 Dubbo 集群的负载均衡——
 * 各值一一映射到 Dubbo {@code loadbalance}(见 {@code RemoteJobExecutor})。LOCAL 任务无意义。
 * 与其它枚举一致:落库/序列化都以 code 为稳定契约(@JsonValue),新增只追加、不重排。
 *
 * @author Lucky
 */
@Getter
@AllArgsConstructor
@Schema(description = "路由策略")
public enum RouteStrategy implements BaseEnum, Serializable {

    @Schema(description = "轮询")
    ROUND_ROBIN(0, "轮询"),

    @Schema(description = "随机")
    RANDOM(1, "随机"),

    @Schema(description = "最少活跃")
    LEAST_ACTIVE(2, "最少活跃"),

    @Schema(description = "一致性哈希")
    CONSISTENT_HASH(3, "一致性哈希"),
    /**
     * 分片广播：一次触发向该 appName 的<b>全部在线执行器实例</b>各发一次，每实例携带
     * shardIndex/shardTotal(经 Dubbo attachment，执行器用 {@code JobContext} 读取)，每分片独立成一行日志。
     * 任一分片失败视为本轮失败(走重试/告警)。执行器实例列表来自 Dubbo 注册中心目录，无需自建地址簿。
     */
    @Schema(description = "分片广播")
    SHARDING_BROADCAST(4, "分片广播");

    @JsonValue
    private final Integer code;
    private final String desc;

    @JsonCreator
    public static RouteStrategy of(Integer code) {
        return Arrays.stream(values())
                .filter(e -> e.code.equals(code))
                .findFirst()
                .orElse(ROUND_ROBIN);
    }
}
