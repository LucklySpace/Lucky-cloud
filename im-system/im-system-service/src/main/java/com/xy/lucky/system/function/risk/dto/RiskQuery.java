package com.xy.lucky.system.function.risk.dto;

import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record RiskQuery(
        @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        String keyword,
        Short status,
        Short actionType,
        Long userId,
        String scene,
        String action,
        String reasonCode
) implements AdminPage {
}
