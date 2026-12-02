package com.xy.lucky.rpc.api.quartz.dto;

import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy;
import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 任务信息 DTO
 *
 * @author Lucky
 */
@Data
@Schema(description = "任务信息DTO")
public class TaskInfoDto implements Serializable {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "任务名称")
    @NotBlank(message = "任务名称不能为空")
    private String jobName;

    @Schema(description = "任务分组")
    @NotBlank(message = "任务分组不能为空")
    private String jobGroup;

    @Schema(description = "任务描述")
    private String description;

    // 不做 @NotBlank:REMOTE 任务本就不需要 jobClass(留空)。是否必填按 triggerType 分场景校验,
    // 由 TaskDubboServiceImpl.validate 统一裁决(LOCAL 必填 jobClass、REMOTE 必填 appName+jobHandler)。
    @Schema(description = "任务执行类全限定名或Bean名称(LOCAL 必填,REMOTE 留空)")
    private String jobClass;

    @Schema(description = "Cron表达式")
    private String cronExpression;

    @Schema(description = "执行间隔(毫秒)")
    private Long repeatInterval;

    @Schema(description = "调度类型")
    @NotNull(message = "调度类型不能为空")
    private ScheduleType scheduleType;

    @Schema(description = "并发策略")
    @NotNull(message = "并发策略不能为空")
    private ConcurrencyStrategy concurrencyStrategy;

    @Schema(description = "路由策略(REMOTE 生效):0=轮询 1=随机 2=最少活跃 3=一致性哈希 4=分片广播")
    private RouteStrategy routeStrategy = RouteStrategy.ROUND_ROBIN;

    @Schema(description = "调度过期策略:0=忽略 1=立即执行一次(默认)")
    private MisfireStrategy misfireStrategy = MisfireStrategy.FIRE_ONCE_NOW;

    @Schema(description = "子任务ID列表(逗号分隔):本任务成功后依次触发(对标 xxl-job 子任务依赖)")
    private String childTaskIds;

    @Schema(description = "触发类型")
    @NotNull(message = "触发类型不能为空")
    private TriggerType triggerType;

    @Schema(description = "目标应用名称(Remote模式)")
    private String appName;

    @Schema(description = "任务处理器名称(Remote模式)")
    private String jobHandler;

    @Schema(description = "重试次数")
    private Integer retryCount = 0;

    @Schema(description = "重试间隔(秒)")
    private Integer retryInterval = 10;

    @Schema(description = "任务超时时间(秒)")
    private Integer timeout = 0;

    @Schema(description = "报警邮件")
    private String alarmEmail;

    @Schema(description = "任务参数(JSON字符串)")
    private String jobData;

    @Schema(description = "创建时间")
    private LocalDateTime createdTime;

    @Schema(description = "更新时间")
    private LocalDateTime updatedTime;
}
