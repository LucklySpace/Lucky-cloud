package com.xy.lucky.system.function.logging.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.logging.dto.LogAdminQuery;
import com.xy.lucky.system.function.logging.dto.LogAdminRequest;
import com.xy.lucky.system.function.logging.dto.LogAdminVo;
import com.xy.lucky.system.function.logging.service.LogAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 日志管理 / 链路追踪后台。
 *
 * <p>system 后台直接读取业务库中的日志表，带 traceId 即「链路钻取」——拉出该 trace
 * 跨服务的全部日志(时间序)，分页返回 {@code {list,total}}。
 */
@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/logging")
@Tag(name = "LoggingAdmin", description = "日志管理与链路追踪")
@RequirePermission("im:logging")
public class LogAdminController {

    private final LogAdminService logAdminService;

    @PostMapping("/logs/page")
    @Operation(summary = "日志分页 / 链路钻取", description = "传 traceId 即按链路拉取该 trace 的跨服务全部日志")
    public LogAdminVo.PageResult pageLogs(@Valid @RequestBody LogAdminQuery query) {
        log.debug("日志分页/链路钻取: event=system.logging action=list status=received pageNum={} pageSize={}", query.safePageNum(), query.safePageSize());
        return logAdminService.page(query);
    }

    @GetMapping("/logs/{id}")
    @Operation(summary = "日志详情", description = "按日志 ID 查询完整日志内容、异常堆栈、标签与上下文")
    public LogAdminVo.LogDetail detail(@PathVariable String id) {
        log.debug("日志详情: event=system.logging action=query status=received id={}", id);
        return logAdminService.detail(id);
    }

    @PostMapping("/traces")
    @Operation(summary = "链路追踪视图", description = "按 traceId 聚合链路日志和 Span/服务时间线")
    public LogAdminVo.TraceView trace(@Valid @RequestBody LogAdminQuery query) {
        log.debug("链路追踪视图: event=system.logging action=trace status=received");
        return logAdminService.trace(query);
    }

    @PostMapping("/overview")
    @Operation(summary = "日志分析概览", description = "按筛选条件统计总量、错误率、级别分布、趋势和 TopN")
    public LogAdminVo.Overview overview(@Valid @RequestBody LogAdminQuery query) {
        log.debug("日志分析概览: event=system.logging action=overview status=received");
        return logAdminService.overview(query);
    }

    @GetMapping("/logs/services")
    @Operation(summary = "服务列表(过滤下拉用)")
    public List<String> services(@RequestParam(required = false) String env) {
        log.debug("查询日志服务列表: event=system.logging action=services status=received env={}", env);
        return logAdminService.services(env);
    }

    @PostMapping("/logs/histogram")
    @Operation(summary = "日志量时间直方图")
    public List<LogAdminVo.Bucket> histogram(
            @Valid @RequestBody LogAdminQuery query,
            @RequestParam(defaultValue = "hour") String interval) {
        log.debug("日志量时间直方图: event=system.logging action=histogram status=received interval={}", interval);
        return logAdminService.histogram(query, interval);
    }

    @PostMapping("/logs/batch-delete")
    @Operation(summary = "批量删除日志")
    public LogAdminVo.CleanupResult batchDelete(@Valid @RequestBody LogAdminRequest.BatchDelete request) {
        log.info("批量删除日志: event=system.logging action=delete status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return logAdminService.batchDelete(request);
    }

    @PostMapping("/logs/cleanup")
    @Operation(summary = "按保留期清理日志", description = "支持全局清理或按模块清理；必须 confirmed=true")
    public LogAdminVo.CleanupResult cleanup(@Valid @RequestBody LogAdminRequest.Cleanup request) {
        log.info("按保留期清理日志: event=system.logging action=cleanup status=received module={} confirmed={}", request.module(), request.confirmed());
        return logAdminService.cleanup(request);
    }
}
