package com.xy.lucky.system.function.config.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public final class SystemConfigVo {
    public static final String OFFSET_DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private SystemConfigVo() {
    }

    @Schema(description = "系统参数")
    public record Config(
            @Schema(description = "参数ID") Long id,
            @Schema(description = "参数键") String configKey,
            @Schema(description = "参数名称") String configName,
            @Schema(description = "分类") String category,
            @Schema(description = "作用域：admin/server/client/shared") String scope,
            @Schema(description = "是否允许客户端拉取：1是/0否") Integer clientVisible,
            @Schema(description = "值类型：string/number/boolean/json") String valueType,
            @Schema(description = "参数值") String configValue,
            @Schema(description = "默认值") String defaultValue,
            @Schema(description = "选项JSON") String options,
            @Schema(description = "状态：1启用/0禁用") Integer status,
            @Schema(description = "是否内置") Integer builtIn,
            @Schema(description = "描述") String description,
            @Schema(description = "创建人") Long createdBy,
            @Schema(description = "更新人") Long updatedBy,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-20 10:20:30") OffsetDateTime createdAt,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-20 10:20:30") OffsetDateTime updatedAt
    ) {
    }

    @Schema(description = "客户端运行配置")
    public record ClientConfig(
            @Schema(description = "配置版本") String version,
            @Schema(description = "按参数键展开的配置值") java.util.Map<String, Object> values,
            @Schema(description = "按业务分类展开的配置值") java.util.Map<String, java.util.Map<String, Object>> groups
    ) {
    }
}
