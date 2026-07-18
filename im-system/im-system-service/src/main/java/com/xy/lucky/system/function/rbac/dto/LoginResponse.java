package com.xy.lucky.system.function.rbac.dto;

import java.util.List;

public record LoginResponse(
        String accessToken,
        Long userId,
        List<String> permissions,
        List<String> roles
) {
}
