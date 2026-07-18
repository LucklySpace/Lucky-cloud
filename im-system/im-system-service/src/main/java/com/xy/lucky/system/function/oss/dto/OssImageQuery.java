package com.xy.lucky.system.function.oss.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDateTime;

public record OssImageQuery(
        @JsonAlias("pageNo")
        @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        String keyword,
        String bucketName,
        String contentType,
        String suffix,
        Boolean hasThumbnail,
        LocalDateTime startTime,
        LocalDateTime endTime
) implements AdminPage {
}
