package com.xy.lucky.system.function.security.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class SecurityAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    private SecurityAdminVo() {}

    @Schema(description = "登录设备")
    public record Device(Long deviceId, Long userId, Short deviceType, String deviceName, String osName,
                         String osVersion, String appVersion, String pushToken, String lastIp,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime lastActiveTime,
                         Short status, Long shardKey, String creator,
                         @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                         String updater, @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                         Boolean deleted, @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime deletedTime,
                         String deleter, Integer version) {}

    @Schema(description = "好友黑名单")
    public record Blacklist(Long id, Long userId, Long targetId, String blackReason, Short blackSource,
                            @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime blackUntil,
                            Long shardKey, String creator,
                            @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime createTime,
                            String updater, @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime updateTime,
                            Boolean deleted, @JsonFormat(pattern = DATE_TIME_PATTERN) LocalDateTime deletedTime,
                            String deleter, Integer version) {}
}
