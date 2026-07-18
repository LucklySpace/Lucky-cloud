package com.xy.lucky.system.function.rbac.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SysUserRequest(
        Long id,
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Email @Size(max = 128) String email,
        @Size(min = 6, max = 64) String password,
        @Size(max = 64) String nickname,
        Integer status
) {
}
