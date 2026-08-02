package com.xy.lucky.logging.rpc.impl.query;

import com.xy.lucky.logging.service.LogQueryService;
import com.xy.lucky.rpc.api.logging.dto.LogQueryDto;
import com.xy.lucky.rpc.api.logging.dto.PageResult;
import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import com.xy.lucky.rpc.api.logging.query.LogQueryDubboService;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 日志查询 Dubbo 实现——统一委派给 {@link LogQueryService}(经激活的 LogStore),
 * 与 REST 走同一条多数据源查询链路,不再各自直连仓储。im-system 管理端经此 RPC 查询/钻取链路。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class LogQueryDubboServiceImpl implements LogQueryDubboService {

    private final LogQueryService queryService;

    @Override
    public PageResult<LogRecordVo> query(String module, LocalDateTime start, LocalDateTime end,
                                         LogLevel level, String service, String env,
                                         int page, int size, String keyword) {
        try {
            return toPageResult(queryService.query(module, start, end, level, service, env, page, size, keyword));
        } catch (Exception ex) {
            log.warn("Dubbo 查询日志失败: {}", ex.getMessage());
            return emptyPage(Math.max(page - 1, 0), size);
        }
    }

    @Override
    public PageResult<LogRecordVo> query(LogQueryDto queryDto) {
        if (queryDto == null) {
            return emptyPage(0, 10);
        }
        int page = queryDto.getPage() != null ? queryDto.getPage() : 1;
        int size = queryDto.getSize() != null ? queryDto.getSize() : 10;
        try {
            // 走带 traceId 的检索:按 traceId 可拉出一条链路的跨服务全部日志(链路追踪)
            return toPageResult(queryService.query(
                    queryDto.getModule(), queryDto.getStart(), queryDto.getEnd(), queryDto.getLevel(),
                    queryDto.getService(), queryDto.getEnv(), queryDto.getTraceId(),
                    page, size, queryDto.getKeyword()));
        } catch (Exception ex) {
            log.warn("Dubbo 查询日志失败: {}", ex.getMessage());
            return emptyPage(Math.max(page - 1, 0), size);
        }
    }

    @Override
    public Map<String, Long> histogram(String module, LocalDateTime start, LocalDateTime end,
                                       LogLevel level, String service, String env,
                                       String keyword, String interval) {
        return queryService.histogram(module, start, end, level, service, env, keyword, interval);
    }

    @Override
    public List<String> listServices(String env) {
        return queryService.listServices(env);
    }

    @Override
    public List<Map<String, Object>> topServices(LocalDateTime start, LocalDateTime end, int limit) {
        return queryService.topServices(start, end, limit);
    }

    @Override
    public List<Map<String, Object>> topAddresses(LocalDateTime start, LocalDateTime end, int limit) {
        return queryService.topAddresses(start, end, limit);
    }

    @Override
    public List<Map<String, Object>> topErrorTypes(LocalDateTime start, LocalDateTime end, int limit) {
        return queryService.topErrorTypes(start, end, limit);
    }

    @Override
    public void deleteBefore(LocalDateTime cutoff) {
        queryService.deleteBefore(cutoff);
    }

    @Override
    public long cleanupBefore(LocalDateTime cutoff) {
        return queryService.deleteBefore(cutoff);
    }

    @Override
    public void deleteModuleBefore(String module, LocalDateTime cutoff) {
        queryService.deleteModuleBefore(module, cutoff);
    }

    @Override
    public long cleanupModuleBefore(String module, LocalDateTime cutoff) {
        return queryService.deleteModuleBefore(module, cutoff);
    }

    @Override
    public long deleteByIds(List<String> ids) {
        return queryService.deleteByIds(ids);
    }

    private PageResult<LogRecordVo> toPageResult(Page<LogRecordVo> page) {
        return PageResult.<LogRecordVo>builder()
                .content(page.getContent())
                .pageNumber(page.getPageable().getPageNumber())
                .pageSize(page.getPageable().getPageSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    private PageResult<LogRecordVo> emptyPage(int pageNumber, int size) {
        return PageResult.<LogRecordVo>builder()
                .content(List.of())
                .pageNumber(pageNumber)
                .pageSize(size)
                .totalElements(0L)
                .totalPages(0)
                .hasNext(false)
                .hasPrevious(false)
                .build();
    }
}
