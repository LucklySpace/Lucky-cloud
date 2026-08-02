package com.xy.lucky.system.function.audit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.audit.domain.SysAuditLogPo;
import com.xy.lucky.system.function.audit.dto.AdminAuditRecord;
import com.xy.lucky.system.function.audit.dto.AuditCleanupRequest;
import com.xy.lucky.system.function.audit.dto.SystemAuditLogQuery;
import com.xy.lucky.system.function.audit.dto.SystemAuditLogVo;
import com.xy.lucky.system.function.audit.mapper.SysAuditLogMapper;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class SystemAuditLogService {
    private static final int DEFAULT_KEEP_DAYS = 180;

    private final SysAuditLogMapper auditLogMapper;
    private final SysUserMapper userMapper;

    public Page<SysAuditLogPo> page(SystemAuditLogQuery query) {
        QueryWrapper<SysAuditLogPo> wrapper = new QueryWrapper<SysAuditLogPo>()
                .eq("deleted", 0)
                .eq(query.adminUserId() != null, "admin_user_id", query.adminUserId())
                .eq(StringUtils.hasText(query.actionModule()), "action_module", trim(query.actionModule()))
                .eq(StringUtils.hasText(query.actionType()), "action_type", trim(query.actionType()))
                .eq(StringUtils.hasText(query.requestMethod()), "request_method", trim(query.requestMethod()).toUpperCase())
                .eq(query.status() != null, "status", query.status())
                .ge(query.startAt() != null, "created_at", query.startAt())
                .le(query.endAt() != null, "created_at", query.endAt())
                .and(StringUtils.hasText(query.keyword()), q -> q
                        .like("admin_username", trim(query.keyword()))
                        .or()
                        .like("permission", trim(query.keyword()))
                        .or()
                        .like("request_uri", trim(query.keyword()))
                        .or()
                        .like("client_ip", trim(query.keyword()))
                        .or()
                        .like("trace_id", trim(query.keyword())))
                .orderByDesc("created_at")
                .orderByDesc("id");
        return auditLogMapper.selectPage(new Page<>(query.current(), query.size()), wrapper);
    }

    public SysAuditLogPo detail(Long id) {
        SysAuditLogPo po = auditLogMapper.selectById(id);
        if (po == null || Integer.valueOf(1).equals(po.getDeleted())) {
            throw new IllegalArgumentException("审计日志不存在");
        }
        return po;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SystemAuditLogVo.CleanupResult cleanup(AuditCleanupRequest request) {
        OffsetDateTime beforeAt = resolveBeforeAt(request);
        if (beforeAt.isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("清理边界时间不能晚于当前时间");
        }
        QueryWrapper<SysAuditLogPo> countWrapper = new QueryWrapper<SysAuditLogPo>()
                .eq("deleted", 0)
                .lt("created_at", beforeAt);
        Long matched = auditLogMapper.selectCount(countWrapper);
        boolean dryRun = Boolean.TRUE.equals(request.dryRun());
        if (dryRun || matched == 0) {
            log.info("后台审计日志清理预检完成: event=system.audit-log action=cleanup status=preview beforeAt={} matched={} dryRun={}",
                    beforeAt, matched, dryRun);
            return new SystemAuditLogVo.CleanupResult(beforeAt, dryRun, matched, 0L);
        }
        UpdateWrapper<SysAuditLogPo> wrapper = new UpdateWrapper<SysAuditLogPo>()
                .set("deleted", 1)
                .eq("deleted", 0)
                .lt("created_at", beforeAt);
        long deleted = auditLogMapper.update(null, wrapper);
        log.info("后台审计日志清理完成: event=system.audit-log action=cleanup status=success beforeAt={} matched={} deleted={}",
                beforeAt, matched, deleted);
        return new SystemAuditLogVo.CleanupResult(beforeAt, false, matched, deleted);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteLogs(List<Long> ids) {
        UpdateWrapper<SysAuditLogPo> wrapper = new UpdateWrapper<SysAuditLogPo>()
                .set("deleted", 1)
                .eq("deleted", 0)
                .in("id", ids);
        int deleted = auditLogMapper.update(null, wrapper);
        log.info("后台审计日志批量删除完成: event=system.audit-log action=batch-delete status={} requested={} deleted={}",
                deleted > 0 ? "success" : "noop", ids == null ? 0 : ids.size(), deleted);
        return deleted > 0;
    }

    @Async("systemAuditExecutor")
    @Transactional(transactionManager = "systemTransactionManager", propagation = Propagation.REQUIRES_NEW)
    public void record(AdminAuditRecord record) {
        try {
            SysAuditLogPo po = new SysAuditLogPo();
            po.setAdminUserId(record.adminUserId());
            po.setAdminUsername(resolveUsername(record.adminUserId()));
            po.setActionModule(clip(record.actionModule(), 64));
            po.setActionType(clip(record.actionType(), 64));
            po.setPermission(clip(record.permission(), 64));
            po.setRequestMethod(clip(record.requestMethod(), 16));
            po.setRequestUri(clip(record.requestUri(), 512));
            po.setClientIp(clip(record.clientIp(), 64));
            po.setUserAgent(clip(record.userAgent(), 500));
            po.setHttpStatus(record.httpStatus());
            po.setStatus(record.errorMessage() == null && record.httpStatus() != null && record.httpStatus() < 400 ? 1 : 0);
            po.setCostMs(record.costMs());
            po.setErrorMessage(clip(record.errorMessage(), 500));
            po.setTraceId(clip(record.traceId(), 128));
            po.setCreatedAt(OffsetDateTime.now());
            po.setDeleted(0);
            auditLogMapper.insert(po);
        } catch (Exception e) {
            log.warn("记录后台审计日志失败: event=system.audit-log action=record status=degraded userId={} method={} uriLength={} httpStatus={} reason={}",
                    record.adminUserId(), record.requestMethod(),
                    record.requestUri() == null ? 0 : record.requestUri().length(),
                    record.httpStatus(), e.getMessage(), e);
        }
    }

    private OffsetDateTime resolveBeforeAt(AuditCleanupRequest request) {
        if (request.beforeAt() != null) {
            return request.beforeAt();
        }
        int keepDays = request.keepDays() == null ? DEFAULT_KEEP_DAYS : request.keepDays();
        return OffsetDateTime.now().minusDays(keepDays);
    }

    private String resolveUsername(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUserPo user = userMapper.selectById(userId);
        return user == null ? null : user.getUsername();
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private String clip(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return value;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
