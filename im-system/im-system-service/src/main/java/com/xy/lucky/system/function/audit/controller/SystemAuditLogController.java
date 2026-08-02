package com.xy.lucky.system.function.audit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.audit.convert.SystemAuditLogConvert;
import com.xy.lucky.system.function.audit.dto.AuditCleanupRequest;
import com.xy.lucky.system.function.audit.dto.SystemAuditLogQuery;
import com.xy.lucky.system.function.audit.dto.SystemAuditLogRequest;
import com.xy.lucky.system.function.audit.dto.SystemAuditLogVo;
import com.xy.lucky.system.function.audit.service.SystemAuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/system/audit-logs")
@Tag(name = "SystemAuditLog", description = "后台操作审计日志")
@RequirePermission("system:audit")
public class SystemAuditLogController {

    private final SystemAuditLogService auditLogService;
    private final SystemAuditLogConvert auditLogConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询后台审计日志")
    public Page<SystemAuditLogVo.Log> page(@Valid @RequestBody SystemAuditLogQuery query) {
        log.debug("分页查询后台审计日志: event=system.audit action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return auditLogConvert.toPage(auditLogService.page(query));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询后台审计日志详情")
    public SystemAuditLogVo.Log detail(@PathVariable @NotNull @Positive Long id) {
        log.debug("查询后台审计日志详情: event=system.audit action=query status=received id={}", id);
        return auditLogConvert.toVo(auditLogService.detail(id));
    }

    @PostMapping("/cleanup")
    @Operation(summary = "按时间逻辑清理后台审计日志")
    public SystemAuditLogVo.CleanupResult cleanup(@Valid @RequestBody AuditCleanupRequest request) {
        log.info("按时间清理后台审计日志: event=system.audit action=cleanup status=received keepDays={} dryRun={}", request.keepDays(), request.dryRun());
        return auditLogService.cleanup(request);
    }

    @PostMapping("/batch-delete")
    @Operation(summary = "批量删除后台审计日志")
    public Boolean deleteLogs(@Valid @RequestBody SystemAuditLogRequest.BatchDelete request) {
        log.info("批量删除后台审计日志: event=system.audit action=delete status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return auditLogService.deleteLogs(request.ids());
    }
}
