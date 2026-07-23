package com.xy.lucky.system.function.audit.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public final class SystemAuditLogVo {
    public static final String OFFSET_DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private SystemAuditLogVo() {
    }

    @Schema(description = "后台审计日志")
    public record Log(
            @Schema(description = "日志ID") Long id,
            @Schema(description = "管理员ID") Long adminUserId,
            @Schema(description = "管理员账号") String adminUsername,
            @Schema(description = "操作模块") String actionModule,
            @Schema(description = "操作类型") String actionType,
            @Schema(description = "权限点") String permission,
            @Schema(description = "请求方法") String requestMethod,
            @Schema(description = "请求路径") String requestUri,
            @Schema(description = "客户端IP") String clientIp,
            @Schema(description = "User-Agent") String userAgent,
            @Schema(description = "状态：1成功/0失败") Integer status,
            @Schema(description = "HTTP 状态码") Integer httpStatus,
            @Schema(description = "耗时毫秒") Long costMs,
            @Schema(description = "错误信息") String errorMessage,
            @Schema(description = "追踪ID") String traceId,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-20 10:20:30") OffsetDateTime createdAt
    ) {
    }

    @Schema(description = "审计日志清理结果")
    public record CleanupResult(
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "清理边界时间", type = "string", example = "2026-07-20 10:20:30") OffsetDateTime beforeAt,
            @Schema(description = "是否演练") Boolean dryRun,
            @Schema(description = "匹配数量") Long matched,
            @Schema(description = "清理数量") Long deleted
    ) {
    }
}
