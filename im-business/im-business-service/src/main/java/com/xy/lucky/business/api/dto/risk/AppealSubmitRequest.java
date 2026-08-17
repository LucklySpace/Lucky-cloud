package com.xy.lucky.business.api.dto.risk;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AppealSubmitRequest(
        @NotBlank @Size(max = 64) String requestId,
        @NotNull Long punishmentId,
        @NotBlank @Size(max = 1000) String reason
) {
}
