package com.xy.lucky.system.function.content.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class SensitiveWordAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private SensitiveWordAdminVo() {
    }

    @Schema(description = "敏感词")
    public record Word(
            @Schema(description = "敏感词ID") Long id,
            @Schema(description = "敏感词") String word,
            @Schema(description = "分类ID") Long typeId,
            @Schema(description = "匹配方式") Short matchType,
            @Schema(description = "替换词") String replaceWord,
            @Schema(description = "状态") Short status,
            @Schema(description = "命中次数") Long hitCount,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }

    @Schema(description = "敏感词分类")
    public record Type(
            @Schema(description = "分类ID") Long id,
            @Schema(description = "分类编码") String typeCode,
            @Schema(description = "分类名称") String typeName,
            @Schema(description = "处置动作") Short actionType,
            @Schema(description = "风险等级") Integer level,
            @Schema(description = "说明") String description,
            @Schema(description = "状态") Short status,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }
}
