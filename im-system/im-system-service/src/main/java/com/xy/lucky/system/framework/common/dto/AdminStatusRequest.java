package com.xy.lucky.system.framework.common.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AdminStatusRequest(
        @NotNull @Positive Long id,
        @NotNull Short status,
        Long operatorId,
        String remark
) {
}
