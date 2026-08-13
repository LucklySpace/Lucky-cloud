package com.xy.lucky.system.function.sms.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDateTime;

/**
 * 短信发送记录分页查询。
 *
 * <p>{@code phone} 为管理员输入的完整手机号（仅用于查询，服务端 SHA-256 后按 phone_hash 精确匹配，
 * 不参与展示、不落库）。时间区间可选。
 */
@Schema(description = "短信发送记录分页查询")
public record SmsQuery(
        @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
        @Schema(description = "关键字（task_id / 脱敏号 / 错误码）") String keyword,
        @Schema(description = "完整手机号（仅查询，服务端哈希匹配）") String phone,
        @Schema(description = "任务ID") String taskId,
        @Schema(description = "场景") String scene,
        @Schema(description = "泳道 domestic/international") String lane,
        @Schema(description = "渠道") String channel,
        @Schema(description = "状态 ACCEPTED/SENT/FAILED/DEAD/EXPIRED") String status,
        @Schema(description = "起始时间") LocalDateTime startTime,
        @Schema(description = "截止时间") LocalDateTime endTime
) implements AdminPage {
}
