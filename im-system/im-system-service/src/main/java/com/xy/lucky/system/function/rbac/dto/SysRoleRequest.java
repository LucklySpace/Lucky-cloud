package com.xy.lucky.system.function.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SysRoleRequest(
        Long id,
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 64) String name,
        @NotNull List<@NotBlank String> permissions,
        Integer builtIn
) {
}
