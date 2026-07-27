package com.xy.lucky.quartz.core;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.CronScheduleBuilder;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 任务 ⇆ Quartz 编排:以 {@code scheduler_task_info} 为唯一权威源,把任务定义翻译成
 * JobDetail/Trigger 并管理其生命周期。JobKey = jobName@jobGroup(与元数据唯一约束对应)。
 *
 * <p>调度语义:
 * - CRON → CronTrigger(misfire=fire-once:错过的窗口合并补一次,不轰炸);
 * - FIXED_RATE → SimpleTrigger repeatForever;
 * - FIXED_DELAY → 只排「第一枪」one-shot,后续由 {@link DispatchJob} 执行完自排(Quartz 无原生 fixed-delay);
 * - SERIAL → {@link SerialDispatchJob}(集群级不并发),PARALLEL → {@link DispatchJob}。
 *
 * <p>集群:Quartz JDBC JobStore(isClustered)保证同一触发只被一个节点抢到,
 * 本类的所有操作(增删改触发器)对全集群生效——这就是「分布式」的落点。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskScheduleManager {

    static final String TRIGGER_GROUP = "MAIN";

    private final Scheduler scheduler;

    /** 注册并启动调度(任务须为 RUNNING 前置状态;幂等:同键已存在则先移除重建)。 */
    public void schedule(TaskInfoEntity task) {
        try {
            JobKey jobKey = jobKeyOf(task);
            if (scheduler.checkExists(jobKey)) {
                scheduler.deleteJob(jobKey);
            }
            JobDataMap data = new JobDataMap();
            data.put(DispatchJob.KEY_TASK_ID, task.getId());
            JobDetail detail = JobBuilder.newJob(jobClassOf(task))
                    .withIdentity(jobKey)
                    .usingJobData(data)
                    .storeDurably() // 重试/续排触发器要挂在既有 JobDetail 上,触发器清空后 Job 不能被顺带删除
                    .build();
            scheduler.scheduleJob(detail, buildTrigger(task));
            log.info("任务已注册调度: {}/{} type={} concurrency={}",
                    task.getJobGroup(), task.getJobName(), task.getScheduleType(), task.getConcurrencyStrategy());
        } catch (SchedulerException e) {
            throw new IllegalStateException("注册调度失败: " + task.getJobName(), e);
        }
    }

    /** 摘除调度(任务与其全部触发器,含在途重试触发器)。 */
    public void unschedule(TaskInfoEntity task) {
        try {
            scheduler.deleteJob(jobKeyOf(task));
        } catch (SchedulerException e) {
            throw new IllegalStateException("摘除调度失败: " + task.getJobName(), e);
        }
    }

    public void pause(TaskInfoEntity task) {
        try {
            scheduler.pauseJob(jobKeyOf(task));
        } catch (SchedulerException e) {
            throw new IllegalStateException("暂停调度失败: " + task.getJobName(), e);
        }
    }

    public void resume(TaskInfoEntity task) {
        try {
            scheduler.resumeJob(jobKeyOf(task));
        } catch (SchedulerException e) {
            throw new IllegalStateException("恢复调度失败: " + task.getJobName(), e);
        }
    }

    /** 手动触发一次(对标 xxl-job「执行一次」;任务未注册时挂临时 one-shot,不影响正常排程)。 */
    public void triggerNow(TaskInfoEntity task) {
        try {
            JobKey jobKey = jobKeyOf(task);
            if (scheduler.checkExists(jobKey)) {
                scheduler.triggerJob(jobKey);
                return;
            }
            // 停止态任务的「执行一次」:临时 durable Job + 立即触发(执行后 Job 保留,无排程)
            JobDataMap data = new JobDataMap();
            data.put(DispatchJob.KEY_TASK_ID, task.getId());
            JobDetail detail = JobBuilder.newJob(jobClassOf(task))
                    .withIdentity(jobKey)
                    .usingJobData(data)
                    .storeDurably()
                    .build();
            scheduler.addJob(detail, true);
            scheduler.scheduleJob(TriggerBuilder.newTrigger()
                    .withIdentity("manual-" + task.getId() + "-" + UUID.randomUUID(), "MANUAL")
                    .forJob(jobKey)
                    .startNow()
                    .build());
        } catch (SchedulerException e) {
            throw new IllegalStateException("手动触发失败: " + task.getJobName(), e);
        }
    }

    public static JobKey jobKeyOf(TaskInfoEntity task) {
        return JobKey.jobKey(task.getJobName(), task.getJobGroup());
    }

    public static Class<? extends Job> jobClassOf(TaskInfoEntity task) {
        return task.getConcurrencyStrategy() == ConcurrencyStrategy.SERIAL
                ? SerialDispatchJob.class : DispatchJob.class;
    }

    public static Trigger buildTrigger(TaskInfoEntity task) {
        TriggerKey key = TriggerKey.triggerKey("trigger-" + task.getId(), TRIGGER_GROUP);
        TriggerBuilder<Trigger> builder = TriggerBuilder.newTrigger()
                .withIdentity(key)
                .forJob(jobKeyOf(task));
        ScheduleType type = task.getScheduleType();
        if (type == ScheduleType.CRON) {
            return builder.withSchedule(CronScheduleBuilder.cronSchedule(task.getCronExpression())
                    .withMisfireHandlingInstructionFireAndProceed()).build();
        }
        long interval = task.getRepeatInterval() == null ? 0 : task.getRepeatInterval();
        if (interval <= 0) {
            throw new IllegalArgumentException("FIXED_* 任务的 repeatInterval 必须为正: " + task.getJobName());
        }
        if (type == ScheduleType.FIXED_RATE) {
            return builder.withSchedule(SimpleScheduleBuilder.simpleSchedule()
                    .withIntervalInMilliseconds(interval)
                    .repeatForever()
                    .withMisfireHandlingInstructionNextWithRemainingCount()).build();
        }
        // FIXED_DELAY:第一枪 one-shot,后续由 DispatchJob 执行完自排
        return builder.startNow().build();
    }
}
