package com.xy.lucky.system.function.monitor.dto;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ServiceInstancePageQuery(
        @JsonAlias("pageNo")
        @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        @NotBlank String service
) implements AdminPage {

    public <T> Page<T> toPage() {
        return new Page<>(current(), size());
    }
}
