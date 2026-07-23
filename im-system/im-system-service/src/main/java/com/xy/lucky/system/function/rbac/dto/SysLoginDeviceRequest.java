package com.xy.lucky.system.function.rbac.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class SysLoginDeviceRequest {

    private SysLoginDeviceRequest() {
    }

    @Schema(description = "批量删除后台登录设备记录请求")
    public record BatchDelete(
            @Schema(description = "登录设备记录ID列表", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotEmpty
            @Size(max = 500)
            List<@NotNull @Positive Long> ids
    ) {
    }
}
