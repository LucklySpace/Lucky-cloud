package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TaskInfoRepository
        extends JpaRepository<TaskInfoEntity, Long>, JpaSpecificationExecutor<TaskInfoEntity> {

    Optional<TaskInfoEntity> findByJobNameAndJobGroup(String jobName, String jobGroup);

    Optional<TaskInfoEntity> findFirstByJobName(String jobName);

    /** 启动对账用：只取运行态任务，DB 侧过滤（TaskStatus 经 TaskStatusConverter 绑定为 code），避免全表载入。 */
    List<TaskInfoEntity> findByStatus(TaskStatus status);

    long countByStatus(TaskStatus status);

    /** 出现过的执行器 appName（REMOTE 任务），去重。 */
    @Query("select distinct t.appName from TaskInfoEntity t where t.appName is not null and t.appName <> ''")
    List<String> findDistinctAppNames();

    List<TaskInfoEntity> findByAppName(String appName);
}
