package com.xy.lucky.logging.service;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.logging.exception.LoggingException;
import com.xy.lucky.logging.store.LogQuery;
import com.xy.lucky.logging.store.LogStore;
import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 日志查询服务:检索/直方图/TopN/清理全部委派给激活的 {@link LogStore}(多数据源),
 * 与具体存储解耦。查询支持按 {@code traceId} 钻取——一条 traceId 拉出跨服务全链路日志。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LogQueryService {

    private final LogStore logStore;
    private final DiscoveryClient discoveryClient;

    /** 兼容旧签名(无 traceId)。 */
    public Page<LogRecordVo> query(String module, LocalDateTime start, LocalDateTime end, LogLevel level,
                                   String service, String env, int page, int size, String keyword) {
        return query(module, start, end, level, service, env, null, page, size, keyword);
    }

    /** 带 traceId 的检索(链路钻取)。 */
    public Page<LogRecordVo> query(String module, LocalDateTime start, LocalDateTime end, LogLevel level,
                                   String service, String env, String traceId, int page, int size, String keyword) {
        try {
            return logStore.query(new LogQuery(module, service, env, level, traceId, keyword, start, end, page, size));
        } catch (Exception ex) {
            log.warn("查询日志失败: {}", ex.getMessage());
            throw new LoggingException(ResultCode.LOGGING_ERROR, "查询日志失败");
        }
    }

    public Map<String, Long> histogram(String module, LocalDateTime start, LocalDateTime end, LogLevel level,
                                       String service, String env, String keyword, String interval) {
        try {
            return logStore.histogram(new LogQuery(module, service, env, level, null, keyword, start, end, 0, 0), interval);
        } catch (Exception ex) {
            log.warn("直方图查询失败: {}", ex.getMessage());
            return Map.of();
        }
    }

    public List<String> listServices(String env) {
        try {
            return discoveryClient.getServices();
        } catch (Exception ex) {
            return List.of();
        }
    }

    public List<Map<String, Object>> topServices(LocalDateTime start, LocalDateTime end, int limit) {
        return safeTop("services", start, end, limit);
    }

    public List<Map<String, Object>> topAddresses(LocalDateTime start, LocalDateTime end, int limit) {
        return safeTop("addresses", start, end, limit);
    }

    public List<Map<String, Object>> topErrorTypes(LocalDateTime start, LocalDateTime end, int limit) {
        return safeTop("errors", start, end, limit);
    }

    private List<Map<String, Object>> safeTop(String dimension, LocalDateTime start, LocalDateTime end, int limit) {
        try {
            return logStore.top(dimension, start, end, limit);
        } catch (Exception ex) {
            return List.of();
        }
    }

    public long deleteBefore(LocalDateTime cutoff) {
        try {
            long n = logStore.deleteBefore(cutoff);
            log.warn("清理日志: cutoff={}, deleted={}", cutoff, n);
            return n;
        } catch (Exception ex) {
            log.warn("清理日志失败: {}", ex.getMessage());
            return 0;
        }
    }

    public long deleteModuleBefore(String module, LocalDateTime cutoff) {
        try {
            long n = logStore.deleteModuleBefore(module, cutoff);
            log.warn("清理模块日志: module={}, cutoff={}, deleted={}", module, cutoff, n);
            return n;
        } catch (Exception ex) {
            log.warn("清理模块日志失败: {}", ex.getMessage());
            return 0;
        }
    }

    public long deleteByIds(List<String> ids) {
        try {
            long n = logStore.deleteByIds(ids);
            log.warn("批量删除日志: ids={}, deleted={}", ids == null ? 0 : ids.size(), n);
            return n;
        } catch (Exception ex) {
            log.warn("批量删除日志失败: {}", ex.getMessage());
            return 0;
        }
    }
}
