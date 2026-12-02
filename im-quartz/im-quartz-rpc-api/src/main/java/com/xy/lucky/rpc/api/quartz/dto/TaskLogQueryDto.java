package com.xy.lucky.rpc.api.quartz.dto;

import com.xy.lucky.rpc.api.quartz.enums.TriggerSource;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 执行日志分页查询。
 */
@Data
@Schema(description = "任务执行日志查询DTO")
public class TaskLogQueryDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "任务ID(空=全部任务)")
    private Long taskId;

    @Schema(description = "任务名称(模糊)")
    private String jobName;

    @Schema(description = "是否成功(空=全部)")
    private Boolean success;

    @Schema(description = "触发来源")
    private TriggerSource triggerSource;

    @Schema(description = "开始时间下界")
    private LocalDateTime startTimeFrom;

    @Schema(description = "开始时间上界")
    private LocalDateTime startTimeTo;

    @Schema(description = "页码(从1起)")
    private Integer pageNum = 1;

    @Schema(description = "每页条数")
    private Integer pageSize = 20;
}
