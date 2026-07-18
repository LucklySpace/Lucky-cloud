package com.xy.lucky.system.function.i18n.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.Map;

public final class I18nAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private I18nAdminVo() {
    }

    @Schema(description = "语言")
    public record Language(
            @Schema(description = "语言ID") Long id,
            @Schema(description = "语言编码") String localeCode,
            @Schema(description = "语言名称") String languageName,
            @Schema(description = "本地名称") String nativeName,
            @Schema(description = "区域编码") String regionCode,
            @Schema(description = "文字方向") String direction,
            @Schema(description = "回退语言") String fallbackLocale,
            @Schema(description = "是否默认语言") Boolean defaultLocale,
            @Schema(description = "排序") Integer sortOrder,
            @Schema(description = "状态") Short status,
            @Schema(description = "备注") String remark,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "命名空间")
    public record Namespace(
            @Schema(description = "命名空间ID") Long id,
            @Schema(description = "命名空间编码") String namespaceCode,
            @Schema(description = "命名空间名称") String namespaceName,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "描述") String description,
            @Schema(description = "排序") Integer sortOrder,
            @Schema(description = "状态") Short status,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "翻译项")
    public record Message(
            @Schema(description = "翻译项ID") Long id,
            @Schema(description = "命名空间ID") Long namespaceId,
            @Schema(description = "文案 Key") String messageKey,
            @Schema(description = "语言编码") String localeCode,
            @Schema(description = "翻译内容") String messageValue,
            @Schema(description = "源文案") String sourceValue,
            @Schema(description = "值类型") String valueType,
            @Schema(description = "翻译状态") Short translateStatus,
            @Schema(description = "审核状态") Short reviewStatus,
            @Schema(description = "版本 Hash") String versionHash,
            @Schema(description = "翻译人") String translatedBy,
            @Schema(description = "审核人") String reviewedBy,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "发布时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime publishedAt,
            @Schema(description = "备注") String remark,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "语言包")
    public record Bundle(
            @Schema(description = "语言包ID") Long id,
            @Schema(description = "命名空间ID") Long namespaceId,
            @Schema(description = "语言编码") String localeCode,
            @Schema(description = "版本号") Integer versionNo,
            @Schema(description = "发布状态") Short releaseStatus,
            @Schema(description = "词条数") Integer entryCount,
            @Schema(description = "内容 Hash") String bundleHash,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "发布时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime publishTime
    ) {
    }

    @Schema(description = "客户端语言包")
    public record PublicBundle(
            @Schema(description = "命名空间") String namespace,
            @Schema(description = "语言编码") String locale,
            @Schema(description = "版本号") Integer version,
            @Schema(description = "内容 Hash") String hash,
            @Schema(description = "文案 Map") Map<String, String> messages
    ) {
    }
}
