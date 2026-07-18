package com.xy.lucky.system.function.sticker.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class StickerAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private StickerAdminVo() {
    }

    @Schema(description = "表情包")
    public record Pack(
            @Schema(description = "主键") String id,
            @Schema(description = "包编码") String code,
            @Schema(description = "包名称") String name,
            @Schema(description = "描述") String description,
            @Schema(description = "封面桶") String bucket,
            @Schema(description = "封面对象 Key") String objectKey,
            @Schema(description = "封面 URL") String url,
            @Schema(description = "是否启用") Boolean enabled,
            @Schema(description = "热度") Long heat,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "表情项")
    public record Item(
            @Schema(description = "主键") String id,
            @Schema(description = "所属表情包 ID") String packId,
            @Schema(description = "表情名称") String name,
            @Schema(description = "标签") String tags,
            @Schema(description = "桶") String bucket,
            @Schema(description = "对象 Key") String objectKey,
            @Schema(description = "URL") String url,
            @Schema(description = "排序") Integer sort,
            @Schema(description = "内容类型") String contentType,
            @Schema(description = "文件大小") Long fileSize,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "用户收藏表情")
    public record UserSticker(
            @Schema(description = "主键") String id,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "用户名") String userName,
            @Schema(description = "用户昵称") String nickname,
            @Schema(description = "用户头像") String avatar,
            @Schema(description = "表情名称") String name,
            @Schema(description = "桶") String bucket,
            @Schema(description = "对象 Key") String objectKey,
            @Schema(description = "URL") String url,
            @Schema(description = "内容类型") String contentType,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "排序") Integer sort,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "收藏时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "用户收藏表情包")
    public record UserStickerPack(
            @Schema(description = "主键") String id,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "用户名") String userName,
            @Schema(description = "用户昵称") String nickname,
            @Schema(description = "用户头像") String avatar,
            @Schema(description = "表情包 ID") String packId,
            @Schema(description = "表情包编码") String packCode,
            @Schema(description = "表情包名称") String packName,
            @Schema(description = "表情包封面 URL") String packUrl,
            @Schema(description = "表情包是否启用") Boolean packEnabled,
            @Schema(description = "排序") Integer sort,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "收藏时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime
    ) {
    }
}
