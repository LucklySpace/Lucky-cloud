package com.xy.lucky.system.function.security.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class SecurityAdminRequest {
    private SecurityAdminRequest() {}

    @Schema(description = "更新登录设备状态")
    public record DeviceStatus(Long deviceId, Short status) {}

    @Schema(description = "保存好友黑名单")
    public record SaveBlacklist(Long id, Long userId, Long targetId, String blackReason, Short blackSource,
                                @JsonFormat(pattern = SecurityAdminVo.DATE_TIME_PATTERN) LocalDateTime blackUntil) {}
}
