package com.xy.lucky.system.function.rbac.dto;

import java.util.List;

public record MeResponse(
        Long userId,
        String email,
        String nickname,
        Integer status,
        List<String> roles,
        List<String> permissions
) {
}
