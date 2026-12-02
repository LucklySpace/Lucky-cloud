package com.xy.lucky.system.function.email.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDateTime;

/**
 * 邮件发送记录分页查询。邮箱按明文入参、服务端小写归一后 SHA-256 精确匹配（不做模糊）。
 */
@Schema(description = "邮件发送记录查询")
public record EmailQuery(
        @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
        @Schema(description = "关键字（task_id / 脱敏邮箱 / 主题 / 模板）") String keyword,
        @Schema(description = "完整邮箱（仅查询，服务端哈希匹配）") String email,
        @Schema(description = "任务ID") String taskId,
        @Schema(description = "模板 code") String templateCode,
        @Schema(description = "场景") String scene,
        @Schema(description = "状态 SENT/FAILED") String status,
        @Schema(description = "起始时间") LocalDateTime startTime,
        @Schema(description = "截止时间") LocalDateTime endTime
) implements AdminPage {
}
