package com.xy.lucky.quartz.service;

import com.xy.lucky.quartz.core.DispatchJob;
import com.xy.lucky.quartz.core.SerialDispatchJob;
import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.dto.TaskInfoDto;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import org.junit.jupiter.api.Test;
import org.quartz.CronTrigger;
import org.quartz.SimpleTrigger;
import org.quartz.Trigger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 任务定义校验与触发器构造:坏定义必须在入口被拒,不允许进调度器后运行时炸。
 */
class TaskDefinitionTest {

    private TaskInfoDto dto(ScheduleType schedule, TriggerType trigger) {
        TaskInfoDto dto = new TaskInfoDto();
        dto.setJobName("demo");
        dto.setJobGroup("DEFAULT");
        dto.setScheduleType(schedule);
        dto.setTriggerType(trigger);
        dto.setConcurrencyStrategy(ConcurrencyStrategy.SERIAL);
        return dto;
    }

    @Test
    void rejectsInvalidCron() {
        TaskInfoDto dto = dto(ScheduleType.CRON, TriggerType.LOCAL);
        dto.setJobClass("demoJob");
        dto.setCronExpression("not-a-cron");
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CRON");
    }

    @Test
    void rejectsFixedRateWithoutInterval() {
        TaskInfoDto dto = dto(ScheduleType.FIXED_RATE, TriggerType.LOCAL);
        dto.setJobClass("demoJob");
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(dto))
                .hasMessageContaining("repeatInterval");
    }

    @Test
    void rejectsRemoteWithoutHandler() {
        TaskInfoDto dto = dto(ScheduleType.CRON, TriggerType.REMOTE);
        dto.setCronExpression("0 0/5 * * * ?");
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(dto))
                .hasMessageContaining("appName");
    }

    @Test
    void rejectsLocalWithoutJobClass() {
        TaskInfoDto dto = dto(ScheduleType.CRON, TriggerType.LOCAL);
        dto.setCronExpression("0 0/5 * * * ?");
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(dto))
                .hasMessageContaining("jobClass");
    }

    @Test
    void acceptsValidRemoteCron() {
        TaskInfoDto dto = dto(ScheduleType.CRON, TriggerType.REMOTE);
        dto.setCronExpression("0 0 2 * * ?");
        dto.setAppName("im-message");
        dto.setJobHandler("cleanExpiredMessages");
        TaskDubboServiceImpl.validate(dto); // 不抛即通过
    }

    // ==================== 触发器构造 ====================

    private TaskInfoEntity task(ScheduleType type, ConcurrencyStrategy concurrency) {
        TaskInfoEntity task = new TaskInfoEntity();
        task.setId(1L);
        task.setJobName("demo");
        task.setJobGroup("DEFAULT");
        task.setScheduleType(type);
        task.setConcurrencyStrategy(concurrency);
        return task;
    }

    @Test
    void cronTaskBuildsCronTrigger() {
        TaskInfoEntity task = task(ScheduleType.CRON, ConcurrencyStrategy.PARALLEL);
        task.setCronExpression("0 0/5 * * * ?");
        Trigger trigger = TaskScheduleManager.buildTrigger(task);
        assertThat(trigger).isInstanceOf(CronTrigger.class);
        assertThat(((CronTrigger) trigger).getCronExpression()).isEqualTo("0 0/5 * * * ?");
    }

    @Test
    void fixedRateBuildsRepeatingSimpleTrigger() {
        TaskInfoEntity task = task(ScheduleType.FIXED_RATE, ConcurrencyStrategy.PARALLEL);
        task.setRepeatInterval(30_000L);
        Trigger trigger = TaskScheduleManager.buildTrigger(task);
        assertThat(trigger).isInstanceOf(SimpleTrigger.class);
        SimpleTrigger simple = (SimpleTrigger) trigger;
        assertThat(simple.getRepeatInterval()).isEqualTo(30_000L);
        assertThat(simple.getRepeatCount()).isEqualTo(SimpleTrigger.REPEAT_INDEFINITELY);
    }

    /** FIXED_DELAY 只排第一枪 one-shot,后续由 DispatchJob 执行完自排(Quartz 无原生 fixed-delay)。 */
    @Test
    void fixedDelayBuildsOneShotFirstTrigger() {
        TaskInfoEntity task = task(ScheduleType.FIXED_DELAY, ConcurrencyStrategy.PARALLEL);
        task.setRepeatInterval(30_000L);
        Trigger trigger = TaskScheduleManager.buildTrigger(task);
        assertThat(trigger).isInstanceOf(SimpleTrigger.class);
        assertThat(((SimpleTrigger) trigger).getRepeatCount()).isZero();
    }

    /** SERIAL → @DisallowConcurrentExecution 的 Job 类(集群级不并发);PARALLEL → 普通。 */
    @Test
    void concurrencyStrategyPicksJobClass() {
        assertThat(TaskScheduleManager.jobClassOf(task(ScheduleType.CRON, ConcurrencyStrategy.SERIAL)))
                .isEqualTo(SerialDispatchJob.class);
        assertThat(TaskScheduleManager.jobClassOf(task(ScheduleType.CRON, ConcurrencyStrategy.PARALLEL)))
                .isEqualTo(DispatchJob.class);
    }
}
