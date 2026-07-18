package com.xy.lucky.system.function.content.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 批量导入敏感词字典：前端读取字典文件按行拆分后提交词表。
 * matchType / status 为该批词统一属性，缺省 1（精确 / 正常）。
 */
public record SensitiveWordImportRequest(
        @NotNull Long typeId,
        List<String> words,
        Short matchType,
        Short status
) {
}
