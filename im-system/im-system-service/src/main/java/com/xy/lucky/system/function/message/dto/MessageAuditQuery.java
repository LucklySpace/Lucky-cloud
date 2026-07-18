package com.xy.lucky.system.function.message.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.xy.lucky.system.framework.common.dto.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDateTime;

public record MessageAuditQuery(
        @JsonAlias("pageNo")
        @Min(1) long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) long pageSize,
        Long messageId,
        Long sessionId,
        Long fromUserId,
        Long toUserId,
        Long groupId,
        Integer contentType,
        Short deliveryStatus,
        Short outboxStatus,
        LocalDateTime startTime,
        LocalDateTime endTime
) implements AdminPage {
}
