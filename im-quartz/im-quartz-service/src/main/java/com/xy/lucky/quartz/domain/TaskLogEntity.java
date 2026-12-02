package com.xy.lucky.quartz.domain;

import com.xy.lucky.rpc.api.quartz.enums.TriggerSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 任务执行日志(每次触发一行,含重试;对标 xxl-job 的调度日志)。
 */
@Getter
@Setter
@Entity
@Table(name = "scheduler_task_log", indexes = {
        @Index(name = "idx_task_log_task_time", columnList = "task_id, start_time"),
        @Index(name = "idx_task_log_start_time", columnList = "start_time")
})
public class TaskLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "job_name", nullable = false, length = 128)
    private String jobName;

    @Column(name = "job_group", nullable = false, length = 64)
    private String jobGroup;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    /** 毫秒。 */
    @Column(name = "execution_time")
    private Long executionTime;

    @Column(nullable = false)
    private Boolean success = false;

    @Column(name = "exception_info", columnDefinition = "text")
    private String exceptionInfo;

    @Column(name = "result_msg", length = 1024)
    private String resultMsg;

    /** 本次执行是第几次重试(0=首次)。 */
    @Column(name = "retry_count", nullable = false)
    private Integer retryCount = 0;

    /** 执行调度的节点(host:pid),集群排障用。 */
    @Column(name = "execution_node", length = 128)
    private String executionNode;

    /** 触发来源(调度/手动/重试/父任务/过期补跑)。 */
    @Column(name = "trigger_source", nullable = false)
    private TriggerSource triggerSource = TriggerSource.SCHEDULE;

    /** 分片广播时的分片序号/总数;非分片为空。 */
    @Column(name = "shard_index")
    private Integer shardIndex;

    @Column(name = "shard_total")
    private Integer shardTotal;

    /** 由父任务成功触发时回指父任务的日志行。 */
    @Column(name = "parent_log_id")
    private Long parentLogId;
}
