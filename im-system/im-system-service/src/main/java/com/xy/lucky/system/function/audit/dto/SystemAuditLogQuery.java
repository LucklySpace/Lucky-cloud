package com.xy.lucky.system.function.audit.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;

public record SystemAuditLogQuery(
        @JsonAlias("pageNo") @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        String keyword,
        Long adminUserId,
        String actionModule,
        String actionType,
        String requestMethod,
        Integer status,
        OffsetDateTime startAt,
        OffsetDateTime endAt
) implements AdminPage {
}
