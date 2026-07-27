package com.xy.lucky.quartz.core;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.domain.TaskLogEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.quartz.repository.TaskLogRepository;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import lombok.extern.slf4j.Slf4j;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.Scheduler;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.TriggerBuilder;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.ApplicationContext;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.UUID;

/**
 * 任务分发 Job(调度核心;并行版,串行版见 {@link SerialDispatchJob})。
 *
 * <p>一次触发的完整生命周期:载入任务定义 → 执行(LOCAL Bean / REMOTE Dubbo 泛化)→ 写执行日志 →
 * 失败按任务定义重试(one-shot 触发器延后补跑,重试轮次经 JobDataMap 传递,每次重试独立成一行日志,
 * 对标 xxl-job)→ FIXED_DELAY 在执行完成后自排下一次(Quartz 无原生 fixed-delay,SimpleSchedule
 * 是 fixed-rate 语义;上一轮执行结束才起算间隔,只能由 Job 自身续排实现)。
 *
 * <p>任务定义每次触发时从库<b>现读</b>:管理端改参数/禁用后,下一次触发即生效,无需重注册。
 * 状态非 RUNNING 时跳过执行(暂停/停止竞态窗口内的触发不落业务副作用)。
 */
@Slf4j
public class DispatchJob implements Job {

    /** JobDataMap 键:任务 ID(调度身份的唯一携带物,其余全部现读)。 */
    public static final String KEY_TASK_ID = "taskId";
    /** JobDataMap 键:当前重试轮次(仅重试触发器携带;首次触发无此键=0)。 */
    public static final String KEY_RETRY_ROUND = "retryRound";

    private static final String NODE = ManagementFactory.getRuntimeMXBean().getName();

    @Override
    public void execute(JobExecutionContext context) {
        ApplicationContext spring = applicationContext(context);
        TaskInfoRepository taskRepository = spring.getBean(TaskInfoRepository.class);
        TaskLogRepository logRepository = spring.getBean(TaskLogRepository.class);

        JobDataMap data = context.getMergedJobDataMap();
        long taskId = data.getLong(KEY_TASK_ID);
        int retryRound = data.containsKey(KEY_RETRY_ROUND) ? data.getInt(KEY_RETRY_ROUND) : 0;

        TaskInfoEntity task = taskRepository.findById(taskId).orElse(null);
        if (task == null) {
            log.warn("任务已不存在,跳过执行: taskId={}", taskId);
            return;
        }
        if (task.getStatus() != TaskStatus.RUNNING) {
            log.debug("任务非运行态,跳过执行: taskId={}, status={}", taskId, task.getStatus());
            return;
        }

        TaskLogEntity logRow = new TaskLogEntity();
        logRow.setTaskId(task.getId());
        logRow.setJobName(task.getJobName());
        logRow.setJobGroup(task.getJobGroup());
        logRow.setStartTime(LocalDateTime.now());
        logRow.setRetryCount(retryRound);
        logRow.setExecutionNode(NODE);

        long startNanos = System.nanoTime();
        try {
            String result = doExecute(spring, task);
            logRow.setSuccess(true);
            logRow.setResultMsg(truncate(result, 1000));
        } catch (Exception e) {
            logRow.setSuccess(false);
            logRow.setExceptionInfo(truncate(stackTraceOf(e), 8000));
            scheduleRetryIfNeeded(context, task, retryRound, e);
        } finally {
            logRow.setEndTime(LocalDateTime.now());
            logRow.setExecutionTime((System.nanoTime() - startNanos) / 1_000_000);
            saveQuietly(logRepository, logRow);
            scheduleNextFixedDelayIfNeeded(context, task, retryRound);
        }
    }

    private String doExecute(ApplicationContext spring, TaskInfoEntity task) throws Exception {
        if (task.getTriggerType() == TriggerType.REMOTE) {
            return spring.getBean(RemoteJobExecutor.class).execute(
                    task.getAppName(), task.getJobHandler(), task.getJobData(),
                    task.getTimeout() == null ? 0 : task.getTimeout());
        }
        return resolveLocalJob(spring, task.getJobClass()).execute(task.getJobData());
    }

    /** LOCAL:jobClass 先按 Bean 名解析,再按类全名从容器取(两者都要求实现 {@link LocalJob})。 */
    static LocalJob resolveLocalJob(ApplicationContext spring, String jobClass) throws Exception {
        if (jobClass == null || jobClass.isBlank()) {
            throw new IllegalArgumentException("LOCAL 任务的 jobClass 不能为空");
        }
        try {
            Object bean = spring.getBean(jobClass);
            if (bean instanceof LocalJob localJob) {
                return localJob;
            }
            throw new IllegalArgumentException("Bean " + jobClass + " 未实现 LocalJob");
        } catch (NoSuchBeanDefinitionException ignored) {
            Class<?> clazz = Class.forName(jobClass);
            Object bean = spring.getBean(clazz);
            if (bean instanceof LocalJob localJob) {
                return localJob;
            }
            throw new IllegalArgumentException(jobClass + " 未实现 LocalJob");
        }
    }

    /** 失败重试:按任务定义补挂 one-shot 触发器;重试耗尽记告警日志(告警外呼接缝见 im-message webhook 基建)。 */
    private void scheduleRetryIfNeeded(JobExecutionContext context, TaskInfoEntity task, int retryRound, Exception cause) {
        int maxRetry = task.getRetryCount() == null ? 0 : task.getRetryCount();
        if (retryRound >= maxRetry) {
            if (maxRetry > 0) {
                log.error("任务重试耗尽仍失败: task={}/{}, rounds={}, alarmEmail={}, cause={}",
                        task.getJobGroup(), task.getJobName(), retryRound, task.getAlarmEmail(), cause.getMessage());
            }
            return;
        }
        int delaySec = Math.max(1, task.getRetryInterval() == null ? 10 : task.getRetryInterval());
        try {
            Scheduler scheduler = context.getScheduler();
            JobDataMap data = new JobDataMap();
            data.put(KEY_TASK_ID, task.getId());
            data.put(KEY_RETRY_ROUND, retryRound + 1);
            scheduler.scheduleJob(TriggerBuilder.newTrigger()
                    .withIdentity("retry-" + task.getId() + "-" + UUID.randomUUID(), "RETRY")
                    .forJob(context.getJobDetail().getKey())
                    .usingJobData(data)
                    .startAt(Date.from(java.time.Instant.now().plus(Duration.ofSeconds(delaySec))))
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
                    .build());
            log.warn("任务执行失败,已安排第 {} 次重试({}s 后): task={}/{}",
                    retryRound + 1, delaySec, task.getJobGroup(), task.getJobName());
        } catch (Exception e) {
            log.error("安排任务重试失败: task={}/{}", task.getJobGroup(), task.getJobName(), e);
        }
    }

    /** FIXED_DELAY:本轮(含重试轮)结束后续排下一次;重试轮不续排,由首轮触发链负责。 */
    private void scheduleNextFixedDelayIfNeeded(JobExecutionContext context, TaskInfoEntity task, int retryRound) {
        if (task.getScheduleType() != ScheduleType.FIXED_DELAY || retryRound > 0) {
            return;
        }
        Long interval = task.getRepeatInterval();
        if (interval == null || interval <= 0) {
            return;
        }
        try {
            Scheduler scheduler = context.getScheduler();
            JobDataMap data = new JobDataMap();
            data.put(KEY_TASK_ID, task.getId());
            scheduler.scheduleJob(TriggerBuilder.newTrigger()
                    .withIdentity("delay-" + task.getId() + "-" + UUID.randomUUID(), "FIXED_DELAY")
                    .forJob(context.getJobDetail().getKey())
                    .usingJobData(data)
                    .startAt(Date.from(java.time.Instant.now().plusMillis(interval)))
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
                    .build());
        } catch (Exception e) {
            log.error("FIXED_DELAY 续排失败,任务链中断: task={}/{}", task.getJobGroup(), task.getJobName(), e);
        }
    }

    private static ApplicationContext applicationContext(JobExecutionContext context) {
        try {
            return (ApplicationContext) context.getScheduler().getContext().get("applicationContext");
        } catch (Exception e) {
            throw new IllegalStateException("SchedulerContext 缺少 applicationContext(见 QuartzSchedulerConfig)", e);
        }
    }

    private static void saveQuietly(TaskLogRepository repository, TaskLogEntity row) {
        try {
            repository.save(row);
        } catch (Exception e) {
            log.error("执行日志落库失败: task={}/{}", row.getJobGroup(), row.getJobName(), e);
        }
    }

    private static String stackTraceOf(Exception e) {
        java.io.StringWriter writer = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(writer));
        return writer.toString();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
