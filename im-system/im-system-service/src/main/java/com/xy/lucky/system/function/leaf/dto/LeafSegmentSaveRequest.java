package com.xy.lucky.system.function.leaf.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

@Schema(description = "创建或更新 Leaf 号段配置请求")
public record LeafSegmentSaveRequest(
        @NotBlank @Schema(description = "业务 Key") String id,
        @Positive @Schema(description = "当前最大 ID") Long maxId,
        @Positive @Schema(description = "步长") Integer step,
        @Schema(description = "版本号") Integer version
) {
}
