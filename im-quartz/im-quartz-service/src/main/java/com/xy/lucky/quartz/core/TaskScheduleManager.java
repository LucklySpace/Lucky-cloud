package com.xy.lucky.quartz.core;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy;
import com.xy.lucky.rpc.api.quartz.enums.TriggerSource;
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
 * - CRON → CronTrigger(misfire 按任务的 {@code misfireStrategy}:立即补跑一次 / 忽略);
 * - FIXED_RATE → SimpleTrigger repeatForever;
 * - FIXED_DELAY → 只排「第一枪」one-shot,后续由 {@link DispatchJob} 执行完自排(Quartz 无原生 fixed-delay);
 * - SERIAL → {@link SerialDispatchJob}(集群级不并发),其余阻塞策略 → {@link DispatchJob}(在 Job 内裁决丢弃/覆盖)。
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

    /**
     * 注册并启动调度(任务须为 RUNNING 前置状态;幂等:同键已存在则先移除重建)。
     *
     * <p>每次注册发一个新「代际」(generation,UUID)同时写入 JobDetail 与主触发器的 JobDataMap:
     * FIXED_DELAY 续排只在触发器代际与库中 JobDetail 代际一致时进行——重建调度那一刻若上一代
     * 仍有执行在途,它结束后不会再往新 JobDetail 上挂续排触发器(否则一条任务跑出两条链)。
     */
    public void schedule(TaskInfoEntity task) {
        try {
            JobKey jobKey = jobKeyOf(task);
            if (scheduler.checkExists(jobKey)) {
                scheduler.deleteJob(jobKey);
            }
            String generation = UUID.randomUUID().toString();
            JobDataMap data = new JobDataMap();
            data.put(DispatchJob.KEY_TASK_ID, task.getId());
            data.put(DispatchJob.KEY_GENERATION, generation);
            JobDetail detail = JobBuilder.newJob(jobClassOf(task))
                    .withIdentity(jobKey)
                    .usingJobData(data)
                    .storeDurably() // 重试/续排触发器要挂在既有 JobDetail 上,触发器清空后 Job 不能被顺带删除
                    .build();
            Trigger trigger = buildTrigger(task).getTriggerBuilder()
                    .usingJobData(DispatchJob.KEY_GENERATION, generation)
                    .build();
            scheduler.scheduleJob(detail, trigger);
            log.info("任务已注册调度: {}/{} type={} concurrency={}",
                    task.getJobGroup(), task.getJobName(), task.getScheduleType(), task.getConcurrencyStrategy());
        } catch (SchedulerException e) {
            throw new IllegalStateException("注册调度失败: " + task.getJobName(), e);
        }
    }

    /** 任务是否已在调度器注册(JobKey 存在)。 */
    public boolean isScheduled(TaskInfoEntity task) {
        try {
            return scheduler.checkExists(jobKeyOf(task));
        } catch (SchedulerException e) {
            throw new IllegalStateException("查询调度状态失败: " + task.getJobName(), e);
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
        triggerNow(task, null);
    }

    /**
     * 手动触发一次(带参数覆盖):{@code params} 非空时本次执行用它替代任务定义的 jobData(仅本次)。
     * 一律以 MANUAL 组 one-shot 触发器触发(而非 triggerJob),便于携带参数与来源、日志标为「手动」。
     */
    public void triggerNow(TaskInfoEntity task, String params) {
        try {
            JobKey jobKey = jobKeyOf(task);
            if (!scheduler.checkExists(jobKey)) {
                // 停止态任务的「执行一次」:临时 durable Job + 立即触发(执行后 Job 保留,无排程)
                JobDataMap data = new JobDataMap();
                data.put(DispatchJob.KEY_TASK_ID, task.getId());
                JobDetail detail = JobBuilder.newJob(jobClassOf(task))
                        .withIdentity(jobKey)
                        .usingJobData(data)
                        .storeDurably()
                        .build();
                scheduler.addJob(detail, true);
            }
            JobDataMap data = new JobDataMap();
            data.put(DispatchJob.KEY_TASK_ID, task.getId());
            data.put(DispatchJob.KEY_TRIGGER_SOURCE, TriggerSource.MANUAL.getCode());
            if (params != null) {
                data.put(DispatchJob.KEY_PARAMS, params);
            }
            scheduler.scheduleJob(TriggerBuilder.newTrigger()
                    .withIdentity("manual-" + task.getId() + "-" + UUID.randomUUID(), DispatchJob.MANUAL_GROUP)
                    .forJob(jobKey)
                    .usingJobData(data)
                    .startNow()
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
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
        boolean fireOnceNow = task.getMisfireStrategy() != MisfireStrategy.DO_NOTHING; // 默认立即补跑一次(旧行为)
        if (type == ScheduleType.CRON) {
            CronScheduleBuilder cron = CronScheduleBuilder.cronSchedule(task.getCronExpression());
            cron = fireOnceNow ? cron.withMisfireHandlingInstructionFireAndProceed()
                    : cron.withMisfireHandlingInstructionDoNothing();
            return builder.withSchedule(cron).build();
        }
        long interval = task.getRepeatInterval() == null ? 0 : task.getRepeatInterval();
        if (interval <= 0) {
            throw new IllegalArgumentException("FIXED_* 任务的 repeatInterval 必须为正: " + task.getJobName());
        }
        if (type == ScheduleType.FIXED_RATE) {
            SimpleScheduleBuilder simple = SimpleScheduleBuilder.simpleSchedule()
                    .withIntervalInMilliseconds(interval)
                    .repeatForever();
            simple = fireOnceNow ? simple.withMisfireHandlingInstructionNowWithRemainingCount()
                    : simple.withMisfireHandlingInstructionNextWithRemainingCount();
            return builder.withSchedule(simple).build();
        }
        // FIXED_DELAY:第一枪 one-shot,后续由 DispatchJob 执行完自排
        return builder.startNow().build();
    }
}
