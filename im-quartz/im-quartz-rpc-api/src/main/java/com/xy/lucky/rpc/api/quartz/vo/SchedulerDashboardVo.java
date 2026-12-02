package com.xy.lucky.rpc.api.quartz.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 调度看板(对标 xxl-job「运行报表」)。
 */
@Data
@Schema(description = "调度看板")
public class SchedulerDashboardVo implements Serializable {

    @Schema(description = "任务总数")
    private long taskTotal;
    @Schema(description = "运行中任务数")
    private long runningTasks;
    @Schema(description = "暂停任务数")
    private long pausedTasks;
    @Schema(description = "停止任务数")
    private long stoppedTasks;
    @Schema(description = "执行器(appName)数")
    private long executorTotal;
    @Schema(description = "调度中心在线节点数(qrtz_scheduler_state 心跳未过期)")
    private long schedulerNodes;

    @Schema(description = "今日调度次数")
    private long todayTriggers;
    @Schema(description = "今日成功次数")
    private long todaySuccess;
    @Schema(description = "今日失败次数")
    private long todayFailed;
    @Schema(description = "今日成功率(%)")
    private double todaySuccessRate;

    @Schema(description = "日趋势(默认近 7 天)")
    private List<TrendPoint> trend = new ArrayList<>();

    @Schema(description = "失败最多的任务 Top")
    private List<TaskFailStat> topFailedTasks = new ArrayList<>();

    @Data
    @Schema(description = "日趋势点")
    public static class TrendPoint implements Serializable {
        private String date;
        private long total;
        private long success;
        private long failed;
    }

    @Data
    @Schema(description = "任务失败统计")
    public static class TaskFailStat implements Serializable {
        private Long taskId;
        private String jobName;
        private String jobGroup;
        private long failed;
    }
}
