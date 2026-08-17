package com.xy.lucky.business.api.dto.risk;

import com.xy.lucky.rpc.api.risk.enums.ReportReason;
import com.xy.lucky.rpc.api.risk.enums.ReportTargetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportSubmitRequest(
        @NotBlank @Size(max = 64) String requestId,
        @NotNull ReportTargetType targetType,
        @NotBlank @Size(max = 128) String targetId,
        @NotNull ReportReason reason,
        @Size(max = 500) String description
) {
}
