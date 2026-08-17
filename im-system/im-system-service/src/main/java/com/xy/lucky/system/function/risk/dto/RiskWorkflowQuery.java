package com.xy.lucky.system.function.risk.dto;

import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record RiskWorkflowQuery(
        @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        String keyword,
        String status,
        String targetType,
        Long caseId,
        Long userId
) implements AdminPage {
}
