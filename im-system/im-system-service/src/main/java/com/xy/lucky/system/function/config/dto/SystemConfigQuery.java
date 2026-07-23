package com.xy.lucky.system.function.config.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record SystemConfigQuery(
        @JsonAlias("pageNo") @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        String keyword,
        String category,
        String scope,
        Integer clientVisible,
        String valueType,
        Integer status
) implements AdminPage {
}
