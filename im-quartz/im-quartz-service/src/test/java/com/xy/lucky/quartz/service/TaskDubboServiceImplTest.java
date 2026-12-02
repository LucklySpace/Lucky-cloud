package com.xy.lucky.quartz.service;

import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.quartz.repository.TaskLogRepository;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.task.TaskDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 批量启停:每项经代理独立事务、失败计数真实;startTask 对已运行且已注册任务幂等。
 */
class TaskDubboServiceImplTest {

    private TaskInfoRepository taskRepository;
    private TaskScheduleManager scheduleManager;
    private TaskDubboService self;
    private TaskDubboServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        taskRepository = mock(TaskInfoRepository.class);
        scheduleManager = mock(TaskScheduleManager.class);
        self = mock(TaskDubboService.class);
        ObjectProvider<TaskDubboService> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(self);
        service = new TaskDubboServiceImpl(taskRepository, mock(TaskLogRepository.class), scheduleManager,
                mock(com.xy.lucky.quartz.core.RemoteJobExecutor.class), mock(org.springframework.jdbc.core.JdbcTemplate.class), provider);
    }

    private TaskInfoEntity task(long id, TaskStatus status) {
        TaskInfoEntity task = new TaskInfoEntity();
        task.setId(id);
        task.setJobName("job-" + id);
        task.setJobGroup("DEFAULT");
        task.setStatus(status);
        when(taskRepository.findById(id)).thenReturn(Optional.of(task));
        return task;
    }

    @Test
    void batchStartGoesThroughProxyPerItemAndCountsOnlySuccesses() {
        doThrow(new IllegalArgumentException("任务不存在")).when(self).startTask(2L);

        assertThat(service.batchStart(List.of(1L, 2L, 3L))).isEqualTo(2);

        verify(self).startTask(1L);
        verify(self).startTask(2L);
        verify(self).startTask(3L);
        verify(taskRepository, never()).findById(any()); // 本类方法未被直接调用,全部经代理
    }

    @Test
    void batchStopGoesThroughProxyPerItemAndCountsOnlySuccesses() {
        doThrow(new IllegalStateException("摘除调度失败")).when(self).stopTask(3L);

        assertThat(service.batchStop(List.of(1L, 3L))).isEqualTo(1);

        verify(self).stopTask(1L);
        verify(self).stopTask(3L);
    }

    /** 回归守护:批量方法不得再挂方法级 @Transactional(否则每项子事务被外层裹住,失败一项全体回滚而计数照加)。 */
    @Test
    void batchMethodsAreNotTransactional() throws NoSuchMethodException {
        assertThat(TaskDubboServiceImpl.class.getMethod("batchStart", List.class).isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(TaskDubboServiceImpl.class.getMethod("batchStop", List.class).isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(TaskDubboServiceImpl.class.getMethod("startTask", Long.class).isAnnotationPresent(Transactional.class)).isTrue();
        assertThat(TaskDubboServiceImpl.class.getMethod("stopTask", Long.class).isAnnotationPresent(Transactional.class)).isTrue();
    }

    @Test
    void startTaskIsIdempotentWhenAlreadyRunningAndScheduled() {
        TaskInfoEntity task = task(1L, TaskStatus.RUNNING);
        when(scheduleManager.isScheduled(task)).thenReturn(true);

        assertThat(service.startTask(1L)).isTrue();

        verify(scheduleManager, never()).schedule(any());
        verify(taskRepository, never()).save(any());
    }

    /** RUNNING 但调度器无此 Job(漂移):start 应补注册,而不是被幂等短路。 */
    @Test
    void startTaskReschedulesWhenRunningButNotScheduled() {
        TaskInfoEntity task = task(1L, TaskStatus.RUNNING);
        when(scheduleManager.isScheduled(task)).thenReturn(false);
        when(taskRepository.save(task)).thenReturn(task);

        assertThat(service.startTask(1L)).isTrue();

        verify(scheduleManager).schedule(task);
    }

    @Test
    void startTaskSchedulesStoppedTask() {
        TaskInfoEntity task = task(1L, TaskStatus.STOPPED);
        when(taskRepository.save(task)).thenReturn(task);

        assertThat(service.startTask(1L)).isTrue();

        assertThat(task.getStatus()).isEqualTo(TaskStatus.RUNNING);
        verify(scheduleManager).schedule(task);
    }
}
