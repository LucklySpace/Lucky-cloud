package com.xy.lucky.quartz.domain;

import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy;
import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * 任务定义(调度中心元数据;Quartz 的 JobDetail/Trigger 以本表为唯一权威源重建)。
 *
 * <p>jobName+jobGroup 唯一——与 Quartz JobKey 一一对应,防止同键任务重复注册。
 * 枚举按 code(int)落库,与 rpc-api 的 @JsonValue 口径一致。
 */
@Getter
@Setter
@Entity
@Table(name = "scheduler_task_info",
        uniqueConstraints = @UniqueConstraint(name = "uk_task_job_key", columnNames = {"job_name", "job_group"}))
public class TaskInfoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_name", nullable = false, length = 128)
    private String jobName;

    @Column(name = "job_group", nullable = false, length = 64)
    private String jobGroup;

    @Column(length = 512)
    private String description;

    /** LOCAL:Spring Bean 名或实现 LocalJob 的类全名;REMOTE:留空(由 appName+jobHandler 定位)。 */
    @Column(name = "job_class", length = 256)
    private String jobClass;

    @Column(name = "cron_expression", length = 128)
    private String cronExpression;

    /** FIXED_RATE / FIXED_DELAY 的间隔(毫秒)。 */
    @Column(name = "repeat_interval")
    private Long repeatInterval;

    @Column(name = "schedule_type", nullable = false)
    private ScheduleType scheduleType;

    @Column(name = "concurrency_strategy", nullable = false)
    private ConcurrencyStrategy concurrencyStrategy;

    /** REMOTE:同 appName 多执行器间的选点策略,映射 Dubbo loadbalance;LOCAL 无意义。 */
    @Column(name = "route_strategy", nullable = false)
    private RouteStrategy routeStrategy = RouteStrategy.ROUND_ROBIN;

    /** 调度过期策略(默认立即执行一次=旧行为)。 */
    @Column(name = "misfire_strategy", nullable = false)
    private MisfireStrategy misfireStrategy = MisfireStrategy.FIRE_ONCE_NOW;

    /** 子任务 ID 逗号串:成功后依次触发。 */
    @Column(name = "child_task_ids", length = 256)
    private String childTaskIds;

    @Column(name = "trigger_type", nullable = false)
    private TriggerType triggerType;

    /** REMOTE:执行器应用名(= 执行器 JobHandlerService 的 Dubbo group)。 */
    @Column(name = "app_name", length = 64)
    private String appName;

    /** REMOTE:执行器内处理器名。 */
    @Column(name = "job_handler", length = 128)
    private String jobHandler;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount = 0;

    @Column(name = "retry_interval", nullable = false)
    private Integer retryInterval = 10;

    /** 秒;0=不限(REMOTE 时作为 Dubbo 调用超时)。 */
    @Column(nullable = false)
    private Integer timeout = 0;

    @Column(name = "alarm_email", length = 256)
    private String alarmEmail;

    /** 任务参数(JSON 串,原样传给执行器)。 */
    @Column(name = "job_data", columnDefinition = "text")
    private String jobData;

    @Column(nullable = false)
    private TaskStatus status = TaskStatus.STOPPED;

    @CreationTimestamp
    @Column(name = "created_time", updatable = false)
    private LocalDateTime createdTime;

    @UpdateTimestamp
    @Column(name = "updated_time")
    private LocalDateTime updatedTime;
}
