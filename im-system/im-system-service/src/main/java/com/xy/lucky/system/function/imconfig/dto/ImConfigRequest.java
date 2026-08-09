package com.xy.lucky.system.function.imconfig.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * IM 运行时配置更新请求（按 configKey 定位；创建走种子 SQL / 后台新增）。
 */
@Schema(description = "IM 运行时配置更新请求")
public record ImConfigRequest(
        @NotBlank @Size(max = 128) @Schema(description = "配置键") String configKey,
        @Size(max = 128) @Schema(description = "配置名称（null 不改）") String configName,
        @Schema(description = "配置值（null 不改；json 类型须为合法 JSON）") String configValue,
        @Schema(description = "可见范围 SERVER/CLIENT/BOTH（null 不改）") String scope,
        @Schema(description = "是否启用（null 不改）") Boolean enabled,
        @Size(max = 1024) @Schema(description = "配置说明（null 不改）") String description
) {
}
