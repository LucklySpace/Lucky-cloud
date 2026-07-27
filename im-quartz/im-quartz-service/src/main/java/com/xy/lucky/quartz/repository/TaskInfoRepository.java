package com.xy.lucky.quartz.repository;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface TaskInfoRepository
        extends JpaRepository<TaskInfoEntity, Long>, JpaSpecificationExecutor<TaskInfoEntity> {

    Optional<TaskInfoEntity> findByJobNameAndJobGroup(String jobName, String jobGroup);

    Optional<TaskInfoEntity> findFirstByJobName(String jobName);
}
