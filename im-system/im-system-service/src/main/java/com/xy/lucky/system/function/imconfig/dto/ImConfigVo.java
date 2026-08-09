package com.xy.lucky.system.function.imconfig.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * IM 运行时配置视图。
 */
@Schema(description = "IM 运行时配置")
public record ImConfigVo(
        @Schema(description = "主键") Long id,
        @Schema(description = "配置键") String configKey,
        @Schema(description = "配置名称") String configName,
        @Schema(description = "配置值") String configValue,
        @Schema(description = "值类型", example = "json") String valueType,
        @Schema(description = "可见范围", example = "SERVER") String scope,
        @Schema(description = "是否启用") Boolean enabled,
        @Schema(description = "配置说明") String description,
        @Schema(description = "更新时间") LocalDateTime updateTime
) {
}
