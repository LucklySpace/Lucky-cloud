package com.xy.lucky.system.function.notice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class NoticeAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private NoticeAdminVo() {
    }

    @Schema(description = "系统通知")
    public record Notice(
            @Schema(description = "通知 ID") Long noticeId,
            @Schema(description = "通知类型") Short noticeType,
            @Schema(description = "标题") String title,
            @Schema(description = "内容") String content,
            @Schema(description = "业务载荷") Object payload,
            @Schema(description = "优先级") Short priority,
            @Schema(description = "通知状态") Short noticeStatus,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "发布时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime publishTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "过期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime expireTime,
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

    @Schema(description = "系统通知回执")
    public record Receipt(
            @Schema(description = "主键") Long id,
            @Schema(description = "通知 ID") Long noticeId,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "已读状态") Short readStatus,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "已读时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime readTime,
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

    @Schema(description = "系统消息")
    public record SystemMessage(
            @Schema(description = "消息 ID") Long messageId,
            @Schema(description = "接收用户 ID") Long toId,
            @Schema(description = "消息内容类型") Integer messageContentType,
            @Schema(description = "消息内容") Object message,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "消息时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime messageTime,
            @Schema(description = "客户端临时消息 ID") String messageTempId,
            @Schema(description = "扩展信息") Object extra,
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
