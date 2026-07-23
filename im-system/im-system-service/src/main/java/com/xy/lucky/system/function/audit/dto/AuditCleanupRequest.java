package com.xy.lucky.system.function.audit.dto;

import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;

public record AuditCleanupRequest(
        OffsetDateTime beforeAt,
        @Min(1) Integer keepDays,
        Boolean dryRun
) {
}
