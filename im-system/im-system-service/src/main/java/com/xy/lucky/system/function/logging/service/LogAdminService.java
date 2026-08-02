package com.xy.lucky.system.function.logging.service;

import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import com.xy.lucky.system.function.logging.dto.LogAdminQuery;
import com.xy.lucky.system.function.logging.dto.LogAdminRequest;
import com.xy.lucky.system.function.logging.dto.LogAdminVo;
import com.xy.lucky.system.function.logging.repository.LogAdminRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LogAdminService {

    private static final int TOP_LIMIT = 8;

    private final LogAdminRepository logAdminRepository;

    public LogAdminVo.PageResult page(LogAdminQuery query) {
        LogAdminQuery q = normalizeQuery(query);
        return logAdminRepository.page(q);
    }

    public LogAdminVo.LogDetail detail(String id) {
        if (!StringUtils.hasText(id)) {
            throw new IllegalArgumentException("日志 ID 不能为空");
        }
        LogAdminVo.LogDetail detail = logAdminRepository.detail(id.trim());
        if (detail == null) {
            throw new IllegalArgumentException("日志不存在");
        }
        return detail;
    }

    public LogAdminVo.TraceView trace(LogAdminQuery query) {
        LogAdminQuery q = normalizeQuery(query);
        if (!StringUtils.hasText(q.getTraceId()) || "-".equals(q.getTraceId().trim())) {
            throw new IllegalArgumentException("TraceId 不能为空");
        }
        return logAdminRepository.trace(q);
    }

    public LogAdminVo.Overview overview(LogAdminQuery query) {
        LogAdminQuery q = normalizeQuery(query);
        long total = logAdminRepository.count(q, null);
        long error = logAdminRepository.count(q, LogLevel.ERROR);
        long warn = logAdminRepository.count(q, LogLevel.WARN);
        double errorRate = total <= 0 ? 0 : Math.round((error * 10000.0 / total)) / 100.0;
        Map<String, Long> levels = logAdminRepository.levelCounts(q);
        return new LogAdminVo.Overview(
                total,
                error,
                warn,
                services(q.getEnv()).size(),
                errorRate,
                levels,
                buildHistogram(q, "hour"),
                logAdminRepository.topServices(q, TOP_LIMIT),
                logAdminRepository.topAddresses(q, TOP_LIMIT),
                logAdminRepository.topErrors(q, TOP_LIMIT)
        );
    }

    public List<LogAdminVo.Bucket> histogram(LogAdminQuery query, String interval) {
        LogAdminQuery q = normalizeQuery(query);
        return buildHistogram(q, StringUtils.hasText(interval) ? interval : "hour");
    }

    public List<String> services(String env) {
        return logAdminRepository.services(env);
    }

    public LogAdminVo.CleanupResult batchDelete(LogAdminRequest.BatchDelete request) {
        long deleted = logAdminRepository.deleteByIds(request.ids());
        return new LogAdminVo.CleanupResult(deleted, "日志已删除");
    }

    public LogAdminVo.CleanupResult cleanup(LogAdminRequest.Cleanup request) {
        if (!request.isConfirmed()) {
            throw new IllegalArgumentException("请确认清理操作");
        }
        long deleted = StringUtils.hasText(request.module())
                ? logAdminRepository.cleanupModuleBefore(request.module().trim(), request.cutoff())
                : logAdminRepository.cleanupBefore(request.cutoff());
        return new LogAdminVo.CleanupResult(deleted, "日志清理完成");
    }

    private LogAdminQuery normalizeQuery(LogAdminQuery source) {
        LogAdminQuery q = source == null ? new LogAdminQuery() : source;
        LocalDateTime now = LocalDateTime.now();
        if (q.getEnd() == null) {
            q.setEnd(now);
        }
        if (q.getStart() == null) {
            q.setStart(q.getEnd().minusHours(24));
        }
        return q;
    }

    private List<LogAdminVo.Bucket> buildHistogram(LogAdminQuery q, String interval) {
        return logAdminRepository.histogram(q, interval);
    }
}
