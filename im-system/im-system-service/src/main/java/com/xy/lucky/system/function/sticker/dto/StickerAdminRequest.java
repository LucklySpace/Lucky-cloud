package com.xy.lucky.system.function.sticker.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class StickerAdminRequest {
    private StickerAdminRequest() {
    }

    @Schema(description = "保存表情包")
    public record SavePack(
            @Schema(description = "主键，新增时为空") String id,
            @Schema(description = "包编码") String code,
            @Schema(description = "包名称") String name,
            @Schema(description = "描述") String description,
            @Schema(description = "封面桶") String bucket,
            @Schema(description = "封面对象 Key") String objectKey,
            @Schema(description = "封面 URL") String url,
            @Schema(description = "是否启用") Boolean enabled,
            @Schema(description = "热度") Long heat
    ) {
    }

    @Schema(description = "保存表情项")
    public record SaveItem(
            @Schema(description = "主键，新增时为空") String id,
            @Schema(description = "所属表情包 ID") String packId,
            @Schema(description = "表情名称") String name,
            @Schema(description = "标签") String tags,
            @Schema(description = "桶") String bucket,
            @Schema(description = "对象 Key") String objectKey,
            @Schema(description = "URL") String url,
            @Schema(description = "排序") Integer sort,
            @Schema(description = "内容类型") String contentType,
            @Schema(description = "文件大小") Long fileSize
    ) {
    }

    @Schema(description = "保存用户收藏表情")
    public record SaveUserSticker(
            @Schema(description = "主键，新增时为空") String id,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "表情名称") String name,
            @Schema(description = "桶") String bucket,
            @Schema(description = "对象 Key") String objectKey,
            @Schema(description = "URL") String url,
            @Schema(description = "内容类型") String contentType,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "排序") Integer sort
    ) {
    }

    @Schema(description = "保存用户收藏表情包")
    public record SaveUserStickerPack(
            @Schema(description = "主键，新增时为空") String id,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "表情包 ID") String packId,
            @Schema(description = "排序") Integer sort
    ) {
    }

    @Schema(description = "批量删除表情记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotBlank String> ids
    ) {
    }
}
