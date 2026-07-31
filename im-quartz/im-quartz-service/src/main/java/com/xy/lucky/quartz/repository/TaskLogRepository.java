package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface TaskLogRepository
        extends JpaRepository<TaskLogEntity, Long>, JpaSpecificationExecutor<TaskLogEntity> {

    /**
     * 清理保留期之外的日志(TaskLogCleanupJob 用)：单条 bulk {@code DELETE ... WHERE start_time < ?}，
     * 命中 idx_task_log_start_time，返回删除行数。
     *
     * <p>刻意用 {@code @Modifying @Query} 而非派生 {@code deleteByStartTimeBefore}：后者会先 SELECT 把
     * 全部匹配行载入持久化上下文再逐条 {@code remove}，日志表长期累积后清理时可能一次载入海量行→OOM/变慢。
     * TaskLogEntity 无级联/生命周期回调，bulk 删与逐条删语义等价。</p>
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TaskLogEntity t where t.startTime < :before")
    int deleteByStartTimeBefore(@Param("before") LocalDateTime before);
}
