package com.xy.lucky.system.framework.common.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AdminActionRequest(
        @NotNull @Positive Long id,
        Long operatorId,
        String remark
) {
}
