package com.xy.lucky.system.function.security.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UserDeviceQuery(
        @JsonAlias("pageNo")
        @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        Long userId,
        Long deviceId,
        Short deviceType,
        Short status,
        String appVersion,
        String lastIp
) implements AdminPage {
}
