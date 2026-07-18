package com.xy.lucky.system.function.risk.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class RiskAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private RiskAdminVo() {
    }

    @Schema(description = "登录风控规则")
    public record LoginRule(Long id, String ruleName, Short ruleType, Integer threshold, Integer windowSeconds,
                            Short actionType, Short status, String description,
                            @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                            @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                            Boolean deleted) {
    }

    @Schema(description = "限流规则")
    public record RateLimitRule(Long id, String ruleName, String bizScene, Integer threshold, Integer windowSeconds,
                                Short actionType, Short status, String description,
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
}
