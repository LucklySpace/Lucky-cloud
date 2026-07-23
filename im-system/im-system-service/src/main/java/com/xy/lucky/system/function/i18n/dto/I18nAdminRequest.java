package com.xy.lucky.system.function.i18n.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public final class I18nAdminRequest {
    private I18nAdminRequest() {
    }

    @Schema(description = "保存语言")
    public record SaveLanguage(
            @Schema(description = "语言ID，新增为空") Long id,
            @NotBlank @Schema(description = "语言编码，BCP47，例如 zh-CN/en-US") String localeCode,
            @NotBlank @Schema(description = "语言名称") String languageName,
            @Schema(description = "本地名称") String nativeName,
            @Schema(description = "区域编码") String regionCode,
            @Schema(description = "文字方向：ltr/rtl") String direction,
            @Schema(description = "回退语言") String fallbackLocale,
            @Schema(description = "是否默认语言") Boolean defaultLocale,
            @Schema(description = "排序") Integer sortOrder,
            @Schema(description = "状态：0停用 1启用") Short status,
            @Schema(description = "备注") String remark
    ) {
    }

    @Schema(description = "保存命名空间")
    public record SaveNamespace(
            @Schema(description = "命名空间ID，新增为空") Long id,
            @NotBlank @Schema(description = "命名空间编码，例如 im-system/common/client") String namespaceCode,
            @NotBlank @Schema(description = "命名空间名称") String namespaceName,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "描述") String description,
            @Schema(description = "排序") Integer sortOrder,
            @Schema(description = "状态：0停用 1启用") Short status
    ) {
    }

    @Schema(description = "保存翻译项")
    public record SaveMessage(
            @Schema(description = "翻译项ID，新增为空") Long id,
            @NotNull @Schema(description = "命名空间ID") Long namespaceId,
            @NotBlank @Schema(description = "文案 Key，例如 page.login.title") String messageKey,
            @NotBlank @Schema(description = "语言编码") String localeCode,
            @NotBlank @Schema(description = "翻译内容") String messageValue,
            @Schema(description = "源文案") String sourceValue,
            @Schema(description = "值类型：text/rich/json/plural") String valueType,
            @Schema(description = "翻译状态：0待翻译 1已翻译 2需更新") Short translateStatus,
            @Schema(description = "审核状态：0待审核 1通过 2驳回") Short reviewStatus,
            @Schema(description = "翻译人") String translatedBy,
            @Schema(description = "备注") String remark
    ) {
    }

    @Schema(description = "状态变更")
    public record Status(
            @NotNull @Schema(description = "ID") Long id,
            @NotNull @Schema(description = "状态") Short status
    ) {
    }

    @Schema(description = "审核翻译项")
    public record Review(
            @NotNull @Schema(description = "翻译项ID") Long id,
            @NotNull @Schema(description = "审核状态：1通过 2驳回") Short reviewStatus,
            @Schema(description = "审核人") String reviewedBy
    ) {
    }

    @Schema(description = "批量导入翻译")
    public record BulkUpsertMessages(
            @NotNull @Schema(description = "命名空间ID") Long namespaceId,
            @NotBlank @Schema(description = "语言编码") String localeCode,
            @Schema(description = "值类型：text/rich/json/plural") String valueType,
            @Schema(description = "文案 Map，支持扁平 key 或嵌套 JSON；嵌套对象会按点号展开为 messageKey") Map<String, Object> messages
    ) {
    }

    @Schema(description = "发布语言包")
    public record PublishBundle(
            @NotNull @Schema(description = "命名空间ID") Long namespaceId,
            @NotBlank @Schema(description = "语言编码") String localeCode
    ) {
    }

    @Schema(description = "批量删除翻译项请求")
    public record BatchDeleteMessages(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "翻译项 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
