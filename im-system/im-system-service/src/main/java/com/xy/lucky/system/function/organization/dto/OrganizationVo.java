package com.xy.lucky.system.function.organization.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.OffsetDateTime;
import java.util.List;

public final class OrganizationVo {

    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private OrganizationVo() {
    }

    public record Department(
            Long id,
            Long parentId,
            String code,
            String name,
            Long leaderUserId,
            String phone,
            String email,
            Integer sortOrder,
            Integer status,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime createdAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime updatedAt,
            List<Department> children
    ) {
    }

    public record Post(
            Long id,
            Long departmentId,
            String code,
            String name,
            String description,
            Integer sortOrder,
            Integer status,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime createdAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime updatedAt
    ) {
    }

    public record UserAssignment(Long departmentId, List<Long> postIds) {
    }
}
