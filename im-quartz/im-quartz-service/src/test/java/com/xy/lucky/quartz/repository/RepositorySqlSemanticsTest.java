package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.domain.TaskLogEntity;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 仓储层 SQL 语义验证（H2 内存库）：
 * <ul>
 *   <li>批量删只删保留期之外的旧行、保留新行，返回准确删除数——守护「误配清空全部调度日志」；</li>
 *   <li>{@code findByStatus} 经 TaskStatusConverter 正确按 code 过滤，只取运行态。</li>
 * </ul>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
// 用极简配置替换默认位置，绕开主 application.yml 的 nacos 导入与 Dubbo 配置中心（否则切片测试也会因连不上 nacos 而启动失败）
@TestPropertySource(properties = "spring.config.location=classpath:/jpatest.yml")
class RepositorySqlSemanticsTest {

    @Autowired
    private TaskLogRepository logRepository;
    @Autowired
    private TaskInfoRepository taskRepository;

    @Test
    void deleteByStartTimeBeforeDeletesOnlyOldRowsAndReturnsCount() {
        LocalDateTime now = LocalDateTime.now();
        logRepository.save(logAt(now.minusDays(40))); // 旧：应删
        logRepository.save(logAt(now.minusDays(31))); // 旧：应删
        logRepository.save(logAt(now.minusDays(10))); // 新：保留
        logRepository.save(logAt(now));               // 新：保留

        int deleted = logRepository.deleteByStartTimeBefore(now.minusDays(30));

        assertThat(deleted).isEqualTo(2);
        assertThat(logRepository.count()).isEqualTo(2);
        assertThat(logRepository.findAll())
                .allSatisfy(row -> assertThat(row.getStartTime()).isAfterOrEqualTo(now.minusDays(30)));
    }

    @Test
    void deleteByStartTimeBeforeIsNoOpWhenNothingOldEnough() {
        LocalDateTime now = LocalDateTime.now();
        logRepository.save(logAt(now.minusDays(5)));

        int deleted = logRepository.deleteByStartTimeBefore(now.minusDays(30));

        assertThat(deleted).isZero();
        assertThat(logRepository.count()).isEqualTo(1);
    }

    @Test
    void findByStatusFiltersRunningViaConverter() {
        taskRepository.save(task("r1", TaskStatus.RUNNING));
        taskRepository.save(task("r2", TaskStatus.RUNNING));
        taskRepository.save(task("s1", TaskStatus.STOPPED));
        taskRepository.save(task("p1", TaskStatus.PAUSED));

        List<TaskInfoEntity> running = taskRepository.findByStatus(TaskStatus.RUNNING);

        assertThat(running).hasSize(2)
                .allSatisfy(t -> assertThat(t.getStatus()).isEqualTo(TaskStatus.RUNNING));
    }

    private static TaskLogEntity logAt(LocalDateTime startTime) {
        TaskLogEntity row = new TaskLogEntity();
        row.setTaskId(1L);
        row.setJobName("demo");
        row.setJobGroup("DEFAULT");
        row.setStartTime(startTime);
        return row;
    }

    private static TaskInfoEntity task(String name, TaskStatus status) {
        TaskInfoEntity t = new TaskInfoEntity();
        t.setJobName(name);
        t.setJobGroup("DEFAULT");
        t.setScheduleType(ScheduleType.FIXED_DELAY);
        t.setConcurrencyStrategy(ConcurrencyStrategy.SERIAL);
        t.setTriggerType(TriggerType.LOCAL);
        t.setStatus(status);
        return t;
    }
}
