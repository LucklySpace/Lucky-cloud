package com.xy.lucky.system.function.user.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 按用户 ID 批量查用户名（表格 id→用户名映射用）。 */
public record UserNamesRequest(
        @NotNull(message = "ids 不能为空") List<Long> ids
) {
}
