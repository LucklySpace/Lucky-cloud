package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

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

    /** 看板：区间内总量 / 成功数（已结束的行；end_time 为空=进行中不计）。 */
    @Query("select count(t) from TaskLogEntity t where t.startTime >= :from and t.startTime < :to and t.endTime is not null")
    long countFinished(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("select count(t) from TaskLogEntity t where t.startTime >= :from and t.startTime < :to and t.endTime is not null and t.success = true")
    long countSuccess(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 看板：区间内按天聚合 [日期, 总量, 成功数]（Postgres/H2 均支持 cast(x as date)）。 */
    @Query("select cast(t.startTime as date), count(t), sum(case when t.success = true then 1 else 0 end) "
            + "from TaskLogEntity t where t.startTime >= :from and t.startTime < :to and t.endTime is not null "
            + "group by cast(t.startTime as date) order by cast(t.startTime as date)")
    List<Object[]> dailyStats(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 看板：区间内失败最多的任务 [taskId, jobName, jobGroup, failed]。 */
    @Query("select t.taskId, t.jobName, t.jobGroup, count(t) from TaskLogEntity t "
            + "where t.startTime >= :from and t.startTime < :to and t.endTime is not null and t.success = false "
            + "group by t.taskId, t.jobName, t.jobGroup order by count(t) desc")
    List<Object[]> topFailed(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to, org.springframework.data.domain.Pageable pageable);
}
