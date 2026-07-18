package com.xy.lucky.system.function.leaf.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Leaf 号段配置")
public record LeafSegmentVo(
        @Schema(description = "业务 Key") String id,
        @Schema(description = "当前最大 ID") Long maxId,
        @Schema(description = "步长") Integer step,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
        @Schema(description = "版本号") Integer version
) {
}
