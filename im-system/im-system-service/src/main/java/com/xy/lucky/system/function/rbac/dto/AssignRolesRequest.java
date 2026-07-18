package com.xy.lucky.system.function.rbac.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record AssignRolesRequest(
        @NotNull @Positive Long userId,
        @NotEmpty List<@NotNull @Positive Long> roleIds,
        Long createdBy
) {
}
