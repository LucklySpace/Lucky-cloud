package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TaskLogRepository
        extends JpaRepository<TaskLogEntity, Long>, JpaSpecificationExecutor<TaskLogEntity> {

    /** 清理保留期之外的日志(TaskLogCleanupJob 用;命中 idx_task_log_start_time)。 */
    long deleteByStartTimeBefore(java.time.LocalDateTime before);
}
