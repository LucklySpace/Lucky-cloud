package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface TaskInfoRepository
        extends JpaRepository<TaskInfoEntity, Long>, JpaSpecificationExecutor<TaskInfoEntity> {

    Optional<TaskInfoEntity> findByJobNameAndJobGroup(String jobName, String jobGroup);

    Optional<TaskInfoEntity> findFirstByJobName(String jobName);

    /** 启动对账用：只取运行态任务，DB 侧过滤（TaskStatus 经 TaskStatusConverter 绑定为 code），避免全表载入。 */
    List<TaskInfoEntity> findByStatus(TaskStatus status);
}
