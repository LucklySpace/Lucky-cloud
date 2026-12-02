package com.xy.lucky.quartz.service;

import com.xy.lucky.quartz.core.DispatchJob;
import com.xy.lucky.quartz.core.SerialDispatchJob;
import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.dto.TaskInfoDto;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.quartz.CronTrigger;
import org.quartz.SimpleTrigger;
import org.quartz.Trigger;

import java.lang.reflect.Field;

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

    /**
     * 回归守护:jobClass 不得再挂 @NotBlank(bean 校验)。此前它是必填,导致 @Valid 在网关/控制器层
     * 直接把「合法的 REMOTE 任务(jobClass 留空)」判为违规 → 根本无法创建远程任务。
     * 是否必填改由 {@link TaskDubboServiceImpl#validate} 按 triggerType 分场景裁决。
     */
    @Test
    void jobClassIsNotBeanRequired() throws NoSuchFieldException {
        Field jobClass = TaskInfoDto.class.getDeclaredField("jobClass");
        assertThat(jobClass.isAnnotationPresent(NotBlank.class))
                .as("jobClass 不应有 @NotBlank(REMOTE 任务合法留空)")
                .isFalse();
        // jobName 仍应必填,确认没有误删过头
        assertThat(TaskInfoDto.class.getDeclaredField("jobName").isAnnotationPresent(NotBlank.class)).isTrue();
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

    @Test
    void shardingBroadcastOnlyForRemote() {
        TaskInfoDto local = dto(ScheduleType.CRON, TriggerType.LOCAL);
        local.setJobClass("demoJob");
        local.setCronExpression("0 0 3 * * ?");
        local.setRouteStrategy(com.xy.lucky.rpc.api.quartz.enums.RouteStrategy.SHARDING_BROADCAST);
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(local))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("分片广播");

        TaskInfoDto remote = dto(ScheduleType.CRON, TriggerType.REMOTE);
        remote.setCronExpression("0 0 3 * * ?");
        remote.setAppName("im-database");
        remote.setJobHandler("h");
        remote.setRouteStrategy(com.xy.lucky.rpc.api.quartz.enums.RouteStrategy.SHARDING_BROADCAST);
        TaskDubboServiceImpl.validate(remote); // ok
    }

    @Test
    void childTaskIdsMustBeNumericAndNotSelf() {
        TaskInfoDto dto = dto(ScheduleType.CRON, TriggerType.LOCAL);
        dto.setJobClass("demoJob");
        dto.setCronExpression("0 0 3 * * ?");
        dto.setChildTaskIds("3, 5");
        TaskDubboServiceImpl.validate(dto); // ok
        dto.setChildTaskIds("3,abc");
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(dto)).hasMessageContaining("子任务 ID");
        dto.setId(3L);
        dto.setChildTaskIds("3");
        assertThatThrownBy(() -> TaskDubboServiceImpl.validate(dto)).hasMessageContaining("自身");
    }
}
