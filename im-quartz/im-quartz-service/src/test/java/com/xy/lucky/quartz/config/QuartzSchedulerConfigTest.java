package com.xy.lucky.quartz.config;

import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import org.junit.jupiter.api.Test;
import org.quartz.JobKey;
import org.quartz.ObjectAlreadyExistsException;
import org.quartz.Scheduler;
import org.springframework.boot.quartz.autoconfigure.QuartzProperties;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 启动对账逐条隔离:单条异常不拖累其余;ObjectAlreadyExists 视为已收敛。执行池有界、饱和即拒。
 */
class QuartzSchedulerConfigTest {

    private static TaskInfoEntity task(long id) {
        TaskInfoEntity task = new TaskInfoEntity();
        task.setId(id);
        task.setJobName("job-" + id);
        task.setJobGroup("DEFAULT");
        return task;
    }

    @Test
    void reconcileContinuesPastFailuresAndTreatsAlreadyExistsAsConverged() throws Exception {
        Scheduler scheduler = mock(Scheduler.class);
        TaskScheduleManager manager = mock(TaskScheduleManager.class);
        TaskInfoEntity a = task(1), b = task(2), c = task(3), d = task(4);
        when(scheduler.checkExists(any(JobKey.class))).thenReturn(false);
        when(scheduler.checkExists(TaskScheduleManager.jobKeyOf(d))).thenReturn(true);
        doThrow(new IllegalStateException("注册调度失败", new ObjectAlreadyExistsException("dup")))
                .when(manager).schedule(a);
        doThrow(new IllegalStateException("db down")).when(manager).schedule(b);

        int registered = QuartzSchedulerConfig.reconcile(List.of(a, b, c, d), scheduler, manager);

        assertThat(registered).isEqualTo(1); // 只有 c 真正补注册;a 已存在、b 失败、d 已注册
        verify(manager).schedule(c); // b 的失败没有中断循环
    }

    @Test
    void reconcileSurvivesCheckExistsFailure() throws Exception {
        Scheduler scheduler = mock(Scheduler.class);
        TaskScheduleManager manager = mock(TaskScheduleManager.class);
        TaskInfoEntity a = task(1), b = task(2);
        when(scheduler.checkExists(TaskScheduleManager.jobKeyOf(a))).thenThrow(new org.quartz.SchedulerException("boom"));
        when(scheduler.checkExists(TaskScheduleManager.jobKeyOf(b))).thenReturn(false);

        assertThat(QuartzSchedulerConfig.reconcile(List.of(a, b), scheduler, manager)).isEqualTo(1);
        verify(manager).schedule(b);
    }

    @Test
    void quartzThreadsReadsConfigWithFallback() {
        QuartzProperties props = new QuartzProperties();
        assertThat(QuartzSchedulerConfig.quartzThreads(props)).isEqualTo(QuartzSchedulerConfig.DEFAULT_QUARTZ_THREADS);
        props.getProperties().put(QuartzSchedulerConfig.QUARTZ_THREAD_COUNT, "4");
        assertThat(QuartzSchedulerConfig.quartzThreads(props)).isEqualTo(4);
        props.getProperties().put(QuartzSchedulerConfig.QUARTZ_THREAD_COUNT, "abc");
        assertThat(QuartzSchedulerConfig.quartzThreads(props)).isEqualTo(QuartzSchedulerConfig.DEFAULT_QUARTZ_THREADS);
        assertThat(QuartzSchedulerConfig.quartzThreads(null)).isEqualTo(QuartzSchedulerConfig.DEFAULT_QUARTZ_THREADS);
    }

    /** 池有界:core=n, max=2n, queue=n;占满 3n 后再提交被拒(RejectedExecutionException),不 CallerRuns。 */
    @Test
    void executorIsBoundedAndRejectsWhenSaturated() throws Exception {
        ThreadPoolExecutor pool = QuartzSchedulerConfig.newJobExecutionExecutor(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            assertThat(pool.getCorePoolSize()).isEqualTo(1);
            assertThat(pool.getMaximumPoolSize()).isEqualTo(2);
            Runnable block = () -> {
                try {
                    release.await();
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            };
            pool.submit(block); // core 线程
            pool.submit(block); // 入队(queue=1)
            pool.submit(block); // 队满 → 起第 2 个线程
            assertThatThrownBy(() -> pool.submit(block)).isInstanceOf(RejectedExecutionException.class);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
