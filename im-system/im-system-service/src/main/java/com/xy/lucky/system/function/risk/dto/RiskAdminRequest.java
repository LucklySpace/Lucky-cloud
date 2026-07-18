package com.xy.lucky.system.function.risk.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class RiskAdminRequest {

    private RiskAdminRequest() {
    }

    @Schema(description = "保存登录风控规则")
    public record SaveLoginRule(Long id, String ruleName, Short ruleType, Integer threshold, Integer windowSeconds,
                                Short actionType, Short status, String description) {
    }

    @Schema(description = "保存限流规则")
    public record SaveRateLimitRule(Long id, String ruleName, String bizScene, Integer threshold, Integer windowSeconds,
                                    Short actionType, Short status, String description) {
    }

    @Schema(description = "保存 IP 风控规则")
    public record SaveIpRule(Long id, String ipValue, Short ipType, Short actionType,
                             @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime expireAt,
                             String reason, Short status) {
    }

    @Schema(description = "保存用户封禁")
    public record SaveUserBan(Long id, Long userId, Short banType, Short banScope,
                              @JsonFormat(pattern = RiskAdminVo.DATE_TIME_PATTERN) LocalDateTime banUntil,
                              String reason, Short status, Long operatorId) {
    }
}
