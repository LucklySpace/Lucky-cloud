package com.xy.lucky.system.function.release.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "应用发布分页查询")
public record AppReleaseQuery(
        @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
        @Schema(description = "关键字") String keyword,
        @Schema(description = "应用ID") Long appId,
        @Schema(description = "渠道") String channel,
        @Schema(description = "状态：0草稿 1已发布 2暂停 3下线") Short releaseStatus
) implements AdminPage {
}
