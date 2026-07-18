package com.xy.lucky.system.function.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ImUserStatusRequest(
        @NotNull @Positive Long userId,
        @NotNull Short status
) {
}
