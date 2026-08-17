package com.xy.lucky.system.function.risk.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;

public final class RiskAdminRequest {

    private RiskAdminRequest() {
    }

    @Schema(description = "保存登录风控规则")
    public record SaveLoginRule(Long id, @NotBlank @Size(max = 128) String ruleName,
                                @NotNull @Positive Short ruleType,
                                @NotBlank @Pattern(regexp = "USER|ACCOUNT|DEVICE|IP|TARGET|USER_TARGET|USER_CONTENT") String dimension,
                                @NotNull @Positive Integer threshold, @NotNull @Positive Integer windowSeconds,
                                @NotNull @Min(0) @Max(100) Short score, @NotNull @Min(1) @Max(4) Short actionType,
                                @NotNull @Min(0) @Max(1) Short status, @Size(max = 500) String description) {
    }

    @Schema(description = "保存限流规则")
    public record SaveRateLimitRule(Long id, @NotBlank @Size(max = 128) String ruleName,
                                    @NotBlank @Pattern(regexp = "LOGIN|SMS_SEND|MESSAGE_SEND|FRIEND_REQUEST|GROUP_CREATE|GROUP_INVITE|FILE_UPLOAD|CALL_START|REPORT_SUBMIT") String bizScene,
                                    @NotBlank @Pattern(regexp = "USER|ACCOUNT|DEVICE|IP|TARGET|USER_TARGET|USER_CONTENT") String dimension,
                                    @NotNull @Positive Integer threshold, @NotNull @Positive Integer windowSeconds,
                                    @NotNull @Min(0) @Max(100) Short score, @NotNull @Min(1) @Max(4) Short actionType,
                                    @NotNull @Min(0) @Max(1) Short status, @Size(max = 500) String description) {
    }

    @Schema(description = "保存 IP 风控规则")
    public record SaveIpRule(Long id, @NotBlank @Size(max = 64) String ipValue,
                             @NotNull @Min(1) @Max(2) Short ipType,
                             @NotNull @Min(1) @Max(4) Short actionType,
                             @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime expireAt,
                             @NotBlank @Size(max = 500) String reason, @NotNull @Min(0) @Max(1) Short status) {
    }

    @Schema(description = "保存用户封禁")
    public record SaveUserBan(Long id, @NotNull @Positive Long userId, @NotNull @Min(1) @Max(4) Short banType,
                              @NotNull @Positive Short banScope,
                              @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime banUntil,
                              @NotBlank @Size(max = 500) String reason,
                              @NotNull @Min(0) @Max(1) Short status, Long operatorId) {
    }

    @Schema(description = "保存风险画像")
    public record SaveProfile(Long id, @NotBlank @Pattern(regexp = "USER|DEVICE|IP|GROUP") String subjectType,
                              @NotBlank @Size(max = 128) String subjectKey,
                              @NotNull @Min(0) @Max(100) Short riskScore,
                              @Size(max = 32) List<@NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_:-]{0,63}") String> riskTags,
                              @Size(max = 4000) String featureData,
                              @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime expireAt,
                              @NotNull @Min(0) @Max(1) Short status) {
    }

    @Schema(description = "保存结构化特征规则")
    public record SaveFeatureRule(Long id,
                                  @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{1,63}") String ruleCode,
                                  @NotBlank @Size(max = 128) String ruleName,
                                  @NotBlank @Pattern(regexp = "LOGIN|SMS_SEND|MESSAGE_SEND|FRIEND_REQUEST|GROUP_CREATE|GROUP_INVITE|FILE_UPLOAD|CALL_START|REPORT_SUBMIT") String bizScene,
                                  @NotEmpty @Size(max = 16) List<@Valid RiskRuleCondition> conditions,
                                  @NotNull @Min(0) @Max(100) Short score,
                                  @NotBlank @Pattern(regexp = "ALLOW|RECORD|CHALLENGE|REVIEW|THROTTLE|REJECT|BAN") String action,
                                  @Size(max = 32) List<@NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_:-]{0,63}") String> riskTags,
                                  @NotNull @Min(0) Integer priority, Long ruleVersion,
                                  @NotNull @Min(0) @Max(1) Short status, @Size(max = 500) String description) {
    }

    @Schema(description = "保存分级处罚")
    public record SavePunishment(Long id, @NotNull @Positive Long userId,
                                 @NotBlank @Pattern(regexp = "WARN|MUTE|LIMIT_MESSAGE|LIMIT_STRANGER|LIMIT_FRIEND|LIMIT_GROUP|LIMIT_UPLOAD|FORCE_VERIFY|KICK|TEMP_BAN|PERM_BAN") String punishmentType,
                                 @NotBlank @Pattern(regexp = "RECORD|CHALLENGE|REVIEW|THROTTLE|REJECT|BAN") String action,
                                 @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime startTime,
                                 @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime expireTime,
                                 @NotBlank @Size(max = 500) String reason, Long ruleId, Long operatorId,
                                 @Size(max = 4000) String evidence,
                                 @Pattern(regexp = "NONE|PENDING|APPROVED|REJECTED|CANCELLED") String appealStatus,
                                 @NotNull @Min(0) @Max(1) Short status) {
    }

    @Schema(description = "认领或结案")
    public record HandleCase(@NotNull @Positive Long id,
                             @NotBlank @Pattern(regexp = "PROCESSING|RESOLVED|CLOSED") String status,
                             @Pattern(regexp = "VIOLATION|NO_VIOLATION") String verdict,
                             @Size(max = 500) String resolution,
                             @Schema(description = "结案违规成立时对违规者的一体化处置；NONE 或留空表示仅结案不处置")
                             @Pattern(regexp = "NONE|WARN|MUTE|LIMIT_MESSAGE|LIMIT_STRANGER|LIMIT_FRIEND|LIMIT_GROUP|LIMIT_UPLOAD|FORCE_VERIFY|TEMP_BAN|PERM_BAN") String disposition,
                             @Schema(description = "限时处置的持续时长（小时）；永久封禁/警告可留空")
                             @Positive @Max(8760) Integer durationHours) {
    }

    @Schema(description = "申诉复核")
    public record ReviewAppeal(@NotNull @Positive Long id,
                               @NotBlank @Pattern(regexp = "APPROVED|REJECTED") String status,
                               @Size(max = 1000) String reviewComment) {
    }

    @Schema(description = "批量删除风控记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
