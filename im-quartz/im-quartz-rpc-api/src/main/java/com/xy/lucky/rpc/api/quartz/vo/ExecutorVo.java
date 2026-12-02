package com.xy.lucky.rpc.api.quartz.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 执行器视图(对标 xxl-job「执行器管理」)：一个 appName 对应一个执行器集群，实例地址来自 Dubbo 注册中心目录
 * (调度中心不自建注册表；执行器上下线由 Dubbo/Nacos 心跳维护)。
 */
@Data
@Schema(description = "执行器")
public class ExecutorVo implements Serializable {

    @Schema(description = "执行器应用名(= 任务 appName = 执行器侧 Dubbo group)")
    private String appName;

    @Schema(description = "在线实例地址 host:port(来自 Dubbo 目录)")
    private List<String> addresses = new ArrayList<>();

    @Schema(description = "引用该执行器的任务数")
    private long taskCount;

    @Schema(description = "其中运行中任务数")
    private long runningTaskCount;

    @Schema(description = "目录查询是否成功(false=注册中心不可达/尚未订阅)")
    private boolean discoverable = true;
}
