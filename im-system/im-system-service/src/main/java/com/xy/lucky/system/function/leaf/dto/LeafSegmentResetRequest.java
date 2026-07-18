package com.xy.lucky.system.function.leaf.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record LeafSegmentResetRequest(
        @NotBlank String id,
        @NotNull @PositiveOrZero Long maxId,
        Integer step
) {
}
