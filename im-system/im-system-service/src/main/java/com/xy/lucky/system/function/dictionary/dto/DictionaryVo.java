package com.xy.lucky.system.function.dictionary.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.OffsetDateTime;

public final class DictionaryVo {

    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private DictionaryVo() {
    }

    public record Type(
            Long id,
            String code,
            String name,
            String description,
            Integer status,
            Integer builtIn,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime createdAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime updatedAt
    ) {
    }

    public record Item(
            Long id,
            Long typeId,
            String label,
            String value,
            String description,
            String tagType,
            Integer sortOrder,
            Integer defaultItem,
            Integer status,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime createdAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN) OffsetDateTime updatedAt
    ) {
    }
}
