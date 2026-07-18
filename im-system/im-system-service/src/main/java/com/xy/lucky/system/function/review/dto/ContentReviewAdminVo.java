package com.xy.lucky.system.function.review.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class ContentReviewAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private ContentReviewAdminVo() {
    }

    @Schema(description = "内容审核任务")
    public record Task(
            @Schema(description = "主键") Long id,
            @Schema(description = "审核类型") Short reviewType,
            @Schema(description = "内容类型") Short contentType,
            @Schema(description = "业务类型") String bizType,
            @Schema(description = "目标 ID") Long targetId,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "内容摘要") String contentSummary,
            @Schema(description = "媒体地址") String mediaUrl,
            @Schema(description = "风险等级") Short riskLevel,
            @Schema(description = "审核状态") Short reviewStatus,
            @Schema(description = "处置动作") Short actionType,
            @Schema(description = "AI 审核结果") String aiResult,
            @Schema(description = "审核人 ID") Long reviewerId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "审核时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime reviewedAt,
            @Schema(description = "备注") String remark,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted
    ) {
    }
}
