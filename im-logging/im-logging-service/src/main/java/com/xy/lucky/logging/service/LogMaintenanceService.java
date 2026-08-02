package com.xy.lucky.logging.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 保留期清理:委派给 {@link LogQueryService}(经激活的 LogStore),清理落到当前存储后端
 * (postgres/clickhouse 一致),不再直连 PG 仓储。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LogMaintenanceService {

    private final LogQueryService queryService;

    @Value("${lucky.im.logging.retention.days:7}")
    private int retentionDays;

    @Scheduled(fixedDelayString = "${lucky.im.logging.retention.cleanup-interval-ms:300000}")
    public void cleanupExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        queryService.deleteBefore(cutoff);
        log.info("日志保留期清理完成: event=logging.maintenance action=cleanup-expired status=success cutoff={} retentionDays={}",
                cutoff, retentionDays);
    }
}
