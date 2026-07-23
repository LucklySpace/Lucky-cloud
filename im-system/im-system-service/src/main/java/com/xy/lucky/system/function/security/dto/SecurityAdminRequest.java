package com.xy.lucky.system.function.security.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class SecurityAdminRequest {
    private SecurityAdminRequest() {}

    @Schema(description = "更新登录设备状态")
    public record DeviceStatus(Long deviceId, Short status) {}

    @Schema(description = "保存好友黑名单")
    public record SaveBlacklist(Long id, Long userId, Long targetId, String blackReason, Short blackSource,
                                @JsonFormat(pattern = SecurityAdminVo.DATE_TIME_PATTERN) LocalDateTime blackUntil) {}

    @Schema(description = "批量删除安全记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
