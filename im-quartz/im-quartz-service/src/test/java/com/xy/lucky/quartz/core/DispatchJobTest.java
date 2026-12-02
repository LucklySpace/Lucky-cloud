package com.xy.lucky.quartz.core;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.domain.TaskLogEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.quartz.repository.TaskLogRepository;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerContext;
import org.quartz.Trigger;
import org.quartz.TriggerKey;
import org.springframework.context.ApplicationContext;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DispatchJob 的两条护栏:
 * - FIXED_DELAY 续排「代际守卫」:只有链上触发器组、且触发器代际与库中现存 JobDetail 代际一致才续排;
 * - SERIAL + timeout:上一轮超时后执行体仍在跑,下一次触发跳过(misfire),不并发。
 */
class DispatchJobTest {

    private static final JobKey JOB_KEY = JobKey.jobKey("demo", "DEFAULT");

    private Scheduler scheduler;
    private JobExecutionContext context;
    private JobDetail contextDetail;

    @BeforeEach
    void setUp() throws Exception {
        scheduler = mock(Scheduler.class);
        context = mock(JobExecutionContext.class);
        contextDetail = mock(JobDetail.class);
        when(contextDetail.getKey()).thenReturn(JOB_KEY);
        when(context.getJobDetail()).thenReturn(contextDetail);
        when(context.getScheduler()).thenReturn(scheduler);
    }

    @AfterEach
    void tearDown() {
        DispatchJob.LOCAL_IN_FLIGHT.clear();
    }

    private TaskInfoEntity fixedDelayTask() {
        TaskInfoEntity task = new TaskInfoEntity();
        task.setId(7L);
        task.setJobName("demo");
        task.setJobGroup("DEFAULT");
        task.setScheduleType(ScheduleType.FIXED_DELAY);
        task.setRepeatInterval(1000L);
        return task;
    }

    private void firedTrigger(String group, String generation) {
        Trigger trigger = mock(Trigger.class);
        when(trigger.getKey()).thenReturn(TriggerKey.triggerKey("t", group));
        JobDataMap data = new JobDataMap();
        if (generation != null) {
            data.put(DispatchJob.KEY_GENERATION, generation);
        }
        when(trigger.getJobDataMap()).thenReturn(data);
        when(context.getTrigger()).thenReturn(trigger);
    }

    private void storedDetail(String generation) throws Exception {
        JobDetail stored = mock(JobDetail.class);
        JobDataMap data = new JobDataMap();
        if (generation != null) {
            data.put(DispatchJob.KEY_GENERATION, generation);
        }
        when(stored.getJobDataMap()).thenReturn(data);
        when(scheduler.getJobDetail(JOB_KEY)).thenReturn(stored);
    }

    // ==================== Q1 代际守卫 ====================

    @Test
    void reschedulesWhenGenerationMatchesOnMainTrigger() throws Exception {
        firedTrigger(TaskScheduleManager.TRIGGER_GROUP, "g1");
        storedDetail("g1");

        new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 0);

        ArgumentCaptor<Trigger> captor = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).scheduleJob(captor.capture());
        Trigger next = captor.getValue();
        assertThat(next.getKey().getGroup()).isEqualTo(DispatchJob.FIXED_DELAY_GROUP);
        assertThat(next.getJobKey()).isEqualTo(JOB_KEY);
        assertThat(next.getJobDataMap().getString(DispatchJob.KEY_GENERATION)).isEqualTo("g1");
        assertThat(next.getJobDataMap().getLong(DispatchJob.KEY_TASK_ID)).isEqualTo(7L);
    }

    @Test
    void reschedulesWhenGenerationMatchesOnDelayTrigger() throws Exception {
        firedTrigger(DispatchJob.FIXED_DELAY_GROUP, "g1");
        storedDetail("g1");

        new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 0);

        verify(scheduler).scheduleJob(any(Trigger.class));
    }

    /** 调度已重建(库中 JobDetail 换代)后,旧代际在途执行结束不得再挂链——否则一条任务跑出两条链。 */
    @Test
    void skipsWhenGenerationDiffersFromStoredJobDetail() throws Exception {
        firedTrigger(DispatchJob.FIXED_DELAY_GROUP, "old");
        storedDetail("new");

        new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 0);

        verify(scheduler, never()).scheduleJob(any(Trigger.class));
    }

    /** 无代际的旧触发器(升级前遗留)/JobDetail 已摘除:同样不续排。 */
    @Test
    void skipsWhenGenerationMissingOrJobDetailGone() throws Exception {
        firedTrigger(DispatchJob.FIXED_DELAY_GROUP, null);
        storedDetail("g1");
        new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 0);

        firedTrigger(DispatchJob.FIXED_DELAY_GROUP, "g1");
        when(scheduler.getJobDetail(JOB_KEY)).thenReturn(null);
        new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 0);

        verify(scheduler, never()).scheduleJob(any(Trigger.class));
    }

    /** 手动/重试/DEFAULT 组的触发不开新链(否则「执行一次」会让 FIXED_DELAY 任务多出一条链)。 */
    @Test
    void skipsForNonChainTriggerGroups() throws Exception {
        storedDetail("g1");
        for (String group : List.of("MANUAL", "RETRY", "DEFAULT")) {
            firedTrigger(group, "g1");
            new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 0);
        }
        verify(scheduler, never()).scheduleJob(any(Trigger.class));
    }

    @Test
    void retryRoundNeverReschedules() throws Exception {
        firedTrigger(TaskScheduleManager.TRIGGER_GROUP, "g1");
        storedDetail("g1");
        new DispatchJob().scheduleNextFixedDelayIfNeeded(context, fixedDelayTask(), 1);
        verify(scheduler, never()).scheduleJob(any(Trigger.class));
    }

    // ==================== Q3 SERIAL + timeout ====================

    @Test
    void serialStillRunningOnlyWhileMarkerNotDone() {
        TaskInfoEntity task = fixedDelayTask();
        task.setConcurrencyStrategy(ConcurrencyStrategy.SERIAL);
        assertThat(DispatchJob.isSerialStillRunning(task)).isFalse();

        CompletableFuture<Void> marker = new CompletableFuture<>();
        DispatchJob.LOCAL_IN_FLIGHT.put(task.getId(), marker);
        assertThat(DispatchJob.isSerialStillRunning(task)).isTrue();

        marker.complete(null);
        assertThat(DispatchJob.isSerialStillRunning(task)).isFalse();

        // PARALLEL 不受标记影响
        DispatchJob.LOCAL_IN_FLIGHT.put(task.getId(), new CompletableFuture<>());
        task.setConcurrencyStrategy(ConcurrencyStrategy.PARALLEL);
        assertThat(DispatchJob.isSerialStillRunning(task)).isFalse();
    }

    /**
     * 端到端:SERIAL 任务 timeout=1s,执行体不响应中断一直跑 → 第一次触发超时失败;
     * 第二次触发在执行体仍在跑时到来 → 跳过(不再提交执行体、日志标记跳过);执行体退出后 → 恢复执行。
     */
    @Test
    void serialTimeoutBlocksNextTriggerUntilPreviousRunExits() throws Exception {
        TaskInfoEntity task = fixedDelayTask();
        task.setScheduleType(ScheduleType.CRON);
        task.setStatus(TaskStatus.RUNNING);
        task.setTriggerType(TriggerType.LOCAL);
        task.setConcurrencyStrategy(ConcurrencyStrategy.SERIAL);
        task.setJobClass("stuckJob");
        task.setTimeout(1);
        task.setRetryCount(0);

        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch entered = new CountDownLatch(1);
        LocalJob stuck = params -> {
            entered.countDown();
            // 不响应中断:模拟阻塞在不可中断 IO 上的执行体
            while (release.getCount() > 0) {
                try {
                    release.await();
                } catch (InterruptedException ignored) {
                    // 吞掉中断,继续等
                }
            }
            return "done";
        };
        ExecutorService pool = Executors.newCachedThreadPool();
        TaskInfoRepository taskRepository = mock(TaskInfoRepository.class);
        TaskLogRepository logRepository = mock(TaskLogRepository.class);
        when(taskRepository.findById(7L)).thenReturn(Optional.of(task));

        ApplicationContext spring = mock(ApplicationContext.class);
        when(spring.getBean(TaskInfoRepository.class)).thenReturn(taskRepository);
        when(spring.getBean(TaskLogRepository.class)).thenReturn(logRepository);
        when(spring.getBean(com.xy.lucky.quartz.alarm.AlarmNotifier.class)).thenReturn(mock(com.xy.lucky.quartz.alarm.AlarmNotifier.class));
        when(spring.getBean("jobExecutionExecutor", ExecutorService.class)).thenReturn(pool);
        when(spring.getBean("stuckJob")).thenReturn(stuck);
        SchedulerContext schedulerContext = new SchedulerContext();
        schedulerContext.put("applicationContext", spring);
        when(scheduler.getContext()).thenReturn(schedulerContext);
        JobDataMap merged = new JobDataMap();
        merged.put(DispatchJob.KEY_TASK_ID, 7L);
        when(context.getMergedJobDataMap()).thenReturn(merged);
        firedTrigger(TaskScheduleManager.TRIGGER_GROUP, "g1");

        try {
            DispatchJob job = new SerialDispatchJob();
            job.execute(context); // 第一次:超时
            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(DispatchJob.isSerialStillRunning(task)).isTrue();

            job.execute(context); // 第二次:上一轮仍在跑 → 跳过

            // 执行前先落「进行中」行、结束后回写(同一实例保存两次),跳过轮只落一行 → 共 3 次 save
            ArgumentCaptor<TaskLogEntity> rows = ArgumentCaptor.forClass(TaskLogEntity.class);
            verify(logRepository, times(3)).save(rows.capture());
            TaskLogEntity first = rows.getAllValues().get(1);
            TaskLogEntity second = rows.getAllValues().get(2);
            assertThat(rows.getAllValues().get(0)).isSameAs(first);
            assertThat(first.getSuccess()).isFalse();
            assertThat(first.getExceptionInfo()).contains(JobTimeoutException.class.getSimpleName());
            assertThat(second.getSuccess()).isFalse();
            assertThat(second.getResultMsg()).contains("跳过");
            assertThat(second.getExceptionInfo()).isNull();
            verify(spring, times(1)).getBean(eq("stuckJob")); // 执行体只被提交过一次

            release.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (DispatchJob.isSerialStillRunning(task) && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            assertThat(DispatchJob.isSerialStillRunning(task)).isFalse();

            job.execute(context); // 第三次:执行体已退出 → 正常执行(进行中行 + 回写 = 再 2 次 save)
            verify(logRepository, times(5)).save(rows.capture());
            assertThat(rows.getValue().getSuccess()).isTrue();
        } finally {
            pool.shutdownNow();
        }
    }
}
