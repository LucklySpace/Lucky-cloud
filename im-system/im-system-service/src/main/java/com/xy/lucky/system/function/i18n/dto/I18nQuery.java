package com.xy.lucky.system.function.i18n.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public final class I18nQuery {
    private I18nQuery() {
    }

    @Schema(description = "语言分页查询")
    public record Language(
            @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
            @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
            @Schema(description = "关键字") String keyword,
            @Schema(description = "状态") Short status
    ) implements AdminPage {
    }

    @Schema(description = "命名空间分页查询")
    public record Namespace(
            @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
            @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
            @Schema(description = "关键字") String keyword,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "状态") Short status
    ) implements AdminPage {
    }

    @Schema(description = "翻译项分页查询")
    public record Message(
            @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
            @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
            @Schema(description = "关键字") String keyword,
            @Schema(description = "命名空间ID") Long namespaceId,
            @Schema(description = "语言编码") String localeCode,
            @Schema(description = "翻译状态：0待翻译 1已翻译 2需更新") Short translateStatus,
            @Schema(description = "审核状态：0待审核 1通过 2驳回") Short reviewStatus
    ) implements AdminPage {
    }

    @Schema(description = "发布包分页查询")
    public record Bundle(
            @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
            @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
            @Schema(description = "命名空间ID") Long namespaceId,
            @Schema(description = "语言编码") String localeCode,
            @Schema(description = "发布状态") Short releaseStatus
    ) implements AdminPage {
    }
}
