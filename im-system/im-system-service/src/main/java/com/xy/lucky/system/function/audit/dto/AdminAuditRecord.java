package com.xy.lucky.system.function.audit.dto;

public record AdminAuditRecord(
        Long adminUserId,
        String actionModule,
        String actionType,
        String permission,
        String requestMethod,
        String requestUri,
        String clientIp,
        String userAgent,
        Integer httpStatus,
        Long costMs,
        String errorMessage,
        String traceId
) {
}
