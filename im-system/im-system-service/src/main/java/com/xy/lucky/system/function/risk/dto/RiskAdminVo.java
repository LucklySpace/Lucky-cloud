package com.xy.lucky.system.function.risk.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class RiskAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private RiskAdminVo() {
    }

    @Schema(description = "登录风控规则")
    public record LoginRule(Long id, String ruleName, Short ruleType, String dimension,
                            Integer threshold, Integer windowSeconds, Short score,
                            Short actionType, Short status, String description,
                            @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                            @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                            Boolean deleted) {
    }

    @Schema(description = "限流规则")
    public record RateLimitRule(Long id, String ruleName, String bizScene, String dimension,
                                Integer threshold, Integer windowSeconds, Short score, Short actionType,
                                Short status, String description,
                                @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                                @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                                Boolean deleted) {
    }

    @Schema(description = "IP 风控规则")
    public record IpRule(Long id, String ipValue, Short ipType, Short actionType,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime expireAt,
                         String reason, Short status,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                         Boolean deleted) {
    }

    @Schema(description = "用户封禁记录")
    public record UserBan(Long id, Long userId, Short banType, Short banScope,
                          @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime banUntil,
                          String reason, Short status, Long operatorId,
                          @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                          @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                          Boolean deleted) {
    }

    @Schema(description = "风控决策事件")
    public record Event(Long id, String eventId, String scene, Long userId, String deviceId, String ip,
                        String targetId, String action, String riskLevel, Short score, String reasonCode,
                        String riskTags, String matchedRuleIds, Long decisionMicros,
                        @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime) {
    }

    @Schema(description = "账号、设备、IP 或群风险画像")
    public record Profile(Long id, String subjectType, String subjectKey, Short riskScore,
                          java.util.List<String> riskTags, String featureData,
                          @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime expireAt, Short status,
                          @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                          @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime) {
    }

    @Schema(description = "风险主体关系边")
    public record Association(Long id, String sourceType, String sourceKey, String targetType,
                              String targetKey,
                              @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime firstSeen,
                              @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime lastSeen,
                              Long eventCount) {
    }

    @Schema(description = "结构化特征规则")
    public record FeatureRule(Long id, String ruleCode, String ruleName, String bizScene,
                              java.util.List<RiskRuleCondition> conditions, Short score, String action,
                              java.util.List<String> riskTags,
                              Integer priority, Long ruleVersion, Short status, String description,
                              @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                              @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                              Boolean deleted) {
    }

    @Schema(description = "分级处罚")
    public record Punishment(Long id, Long userId, String punishmentType, String action,
                             @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime startTime,
                             @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime expireTime,
                             String reason, Long ruleId, Long caseId, Long operatorId, String evidence,
                             String appealStatus, Short status,
                             @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                             @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime) {
    }

    @Schema(description = "举报聚合案件")
    public record Case(Long id, String caseNo, String targetType, String targetId, Short priority,
                       String status, Integer reportCount, Long assigneeId, String verdict, String resolution,
                       @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime resolvedAt,
                       @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                       @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime) {
    }

    @Schema(description = "用户举报")
    public record Report(Long id, String requestId, Long reporterId, String targetType, String targetId,
                         String reasonCode, String description, Long caseId, String status,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime) {
    }

    @Schema(description = "举报证据快照")
    public record Evidence(Long id, Long reportId, String evidenceType, String snapshot, String contentHash,
                           @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime) {
    }

    @Schema(description = "处罚申诉")
    public record Appeal(Long id, String requestId, Long punishmentId, Long appellantId, String reason,
                         String status, Long reviewerId, String reviewComment,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime reviewedAt,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime) {
    }
}
