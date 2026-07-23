package com.xy.lucky.system.function.audit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class SystemAuditLogRequest {

    private SystemAuditLogRequest() {
    }

    @Schema(description = "批量删除后台审计日志请求")
    public record BatchDelete(
            @Schema(description = "审计日志ID列表", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotEmpty
            @Size(max = 500)
            List<@NotNull @Positive Long> ids
    ) {
    }
}
