package com.xy.lucky.system.function.relationship.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class RelationshipAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private RelationshipAdminVo() {
    }

    @Schema(description = "好友关系")
    public record Friendship(
            @Schema(description = "主键") Long id,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "好友用户 ID") Long friendId,
            @Schema(description = "关系状态") Short relationStatus,
            @Schema(description = "来源类型") Short friendSourceType,
            @Schema(description = "来源 ID") String sourceId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "成为好友时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime friendSinceTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "最近聊天时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastChatTime,
            @Schema(description = "已读消息序列") Long lastReadSequence,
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

    @Schema(description = "好友申请")
    public record FriendRequest(
            @Schema(description = "主键") Long id,
            @Schema(description = "申请单号") Long applyId,
            @Schema(description = "申请人 ID") Long userId,
            @Schema(description = "被申请人 ID") Long targetId,
            @Schema(description = "申请理由") String applyReason,
            @Schema(description = "申请来源") Short applySource,
            @Schema(description = "申请来源 ID") String applySourceId,
            @Schema(description = "验证类型") Short verifyType,
            @Schema(description = "验证问题") String verifyQuestion,
            @Schema(description = "申请状态") Short applyStatus,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "处理时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime handleTime,
            @Schema(description = "处理人 ID") Long handleId,
            @Schema(description = "处理备注") String handleRemark,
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
}
