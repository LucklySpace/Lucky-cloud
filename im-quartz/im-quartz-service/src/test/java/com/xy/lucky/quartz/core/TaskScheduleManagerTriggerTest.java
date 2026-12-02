package com.xy.lucky.quartz.core;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import org.junit.jupiter.api.Test;
import org.quartz.CronTrigger;
import org.quartz.SimpleTrigger;
import org.quartz.Trigger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 过期策略 → Quartz misfire 指令映射;阻塞策略 → Job 类映射(仅 SERIAL 用 @DisallowConcurrentExecution 版本)。
 */
class TaskScheduleManagerTriggerTest {

    private static TaskInfoEntity task(ScheduleType type, MisfireStrategy misfire) {
        TaskInfoEntity t = new TaskInfoEntity();
        t.setId(1L);
        t.setJobName("j");
        t.setJobGroup("g");
        t.setScheduleType(type);
        t.setCronExpression("0 0 3 * * ?");
        t.setRepeatInterval(60_000L);
        t.setMisfireStrategy(misfire);
        t.setConcurrencyStrategy(ConcurrencyStrategy.PARALLEL);
        return t;
    }

    @Test
    void cronMisfireMapping() {
        Trigger fireOnce = TaskScheduleManager.buildTrigger(task(ScheduleType.CRON, MisfireStrategy.FIRE_ONCE_NOW));
        assertThat(fireOnce.getMisfireInstruction()).isEqualTo(CronTrigger.MISFIRE_INSTRUCTION_FIRE_ONCE_NOW);
        Trigger ignore = TaskScheduleManager.buildTrigger(task(ScheduleType.CRON, MisfireStrategy.DO_NOTHING));
        assertThat(ignore.getMisfireInstruction()).isEqualTo(CronTrigger.MISFIRE_INSTRUCTION_DO_NOTHING);
        // 未设置(存量行/旧调用方)默认与旧行为一致:立即补跑一次
        assertThat(TaskScheduleManager.buildTrigger(task(ScheduleType.CRON, null)).getMisfireInstruction())
                .isEqualTo(CronTrigger.MISFIRE_INSTRUCTION_FIRE_ONCE_NOW);
    }

    @Test
    void fixedRateMisfireMapping() {
        assertThat(TaskScheduleManager.buildTrigger(task(ScheduleType.FIXED_RATE, MisfireStrategy.FIRE_ONCE_NOW)).getMisfireInstruction())
                .isEqualTo(SimpleTrigger.MISFIRE_INSTRUCTION_RESCHEDULE_NOW_WITH_REMAINING_REPEAT_COUNT);
        assertThat(TaskScheduleManager.buildTrigger(task(ScheduleType.FIXED_RATE, MisfireStrategy.DO_NOTHING)).getMisfireInstruction())
                .isEqualTo(SimpleTrigger.MISFIRE_INSTRUCTION_RESCHEDULE_NEXT_WITH_REMAINING_COUNT);
    }

    @Test
    void onlySerialUsesNonConcurrentJobClass() {
        for (ConcurrencyStrategy strategy : ConcurrencyStrategy.values()) {
            TaskInfoEntity t = task(ScheduleType.CRON, null);
            t.setConcurrencyStrategy(strategy);
            Class<?> jobClass = TaskScheduleManager.jobClassOf(t);
            if (strategy == ConcurrencyStrategy.SERIAL) {
                assertThat(jobClass).isEqualTo(SerialDispatchJob.class);
            } else {
                assertThat(jobClass).isEqualTo(DispatchJob.class);
            }
        }
    }
}
