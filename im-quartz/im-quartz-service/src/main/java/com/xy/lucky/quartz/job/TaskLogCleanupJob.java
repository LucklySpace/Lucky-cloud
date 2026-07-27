package com.xy.lucky.quartz.job;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.quartz.core.LocalJob;
import com.xy.lucky.quartz.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 调度日志自清理(LOCAL 任务示范,吃自己的狗粮):删除保留期之外的 scheduler_task_log。
 * 任务定义:triggerType=LOCAL, jobClass=taskLogCleanupJob, 参数 {"retainDays":30}。
 * 日志表每次触发都在涨,不清理会无限增长——这是调度中心自身的真实维护需求。
 */
@Slf4j
@Component("taskLogCleanupJob")
@RequiredArgsConstructor
public class TaskLogCleanupJob implements LocalJob {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final TaskLogRepository taskLogRepository;

    @Override
    @Transactional
    public String execute(String params) throws Exception {
        int retainDays = 30;
        if (StringUtils.hasText(params)) {
            JsonNode node = MAPPER.readTree(params).path("retainDays");
            if (node.isInt() || node.isTextual()) {
                retainDays = Integer.parseInt(node.asText());
            }
        }
        if (retainDays < 1) {
            throw new IllegalArgumentException("retainDays 必须 ≥ 1(误配会清空全部调度日志)");
        }
        long deleted = taskLogRepository.deleteByStartTimeBefore(LocalDateTime.now().minusDays(retainDays));
        String summary = "清理调度日志 " + deleted + " 条(retainDays=" + retainDays + ")";
        log.info("[job] {}", summary);
        return summary;
    }
}
