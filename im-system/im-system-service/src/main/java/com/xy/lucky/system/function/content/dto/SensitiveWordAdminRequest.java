package com.xy.lucky.system.function.content.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;

public final class SensitiveWordAdminRequest {

    private SensitiveWordAdminRequest() {
    }

    @Schema(description = "创建或更新敏感词请求")
    public record SaveWord(
            @Schema(description = "敏感词ID") Long id,
            @Schema(description = "敏感词；新增时必填，更新时可省略") String word,
            @Schema(description = "分类ID") Long typeId,
            @Schema(description = "匹配方式") Short matchType,
            @Schema(description = "替换词") String replaceWord,
            @Schema(description = "状态") Short status,
            @Schema(description = "命中次数") Long hitCount
    ) {
        @JsonIgnore
        @AssertTrue(message = "新增敏感词时，敏感词和分类不能为空")
        public boolean isCreateRequestValid() {
            return id != null || (word != null && !word.isBlank() && typeId != null);
        }
    }

    @Schema(description = "创建或更新敏感词分类请求")
    public record SaveType(
            @Schema(description = "分类ID") Long id,
            @Schema(description = "分类编码") String typeCode,
            @Schema(description = "分类名称；新增时必填，更新时可省略") String typeName,
            @Schema(description = "处置动作") Short actionType,
            @Schema(description = "风险等级") Integer level,
            @Schema(description = "说明") String description,
            @Schema(description = "状态") Short status
    ) {
        @JsonIgnore
        @AssertTrue(message = "新增敏感词分类时，分类名称不能为空")
        public boolean isCreateRequestValid() {
            return id != null || (typeName != null && !typeName.isBlank());
        }
    }
}
