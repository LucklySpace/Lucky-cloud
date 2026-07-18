package com.xy.lucky.system.function.relationship.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class RelationshipAdminRequest {
    private RelationshipAdminRequest() {
    }

    @Schema(description = "保存好友关系")
    public record SaveFriendship(
            @Schema(description = "主键，新增时为空") Long id,
            @Schema(description = "用户 ID") Long userId,
            @Schema(description = "好友用户 ID") Long friendId,
            @Schema(description = "关系状态") Short relationStatus,
            @Schema(description = "来源类型") Short friendSourceType,
            @Schema(description = "来源 ID") String sourceId,
            @JsonFormat(pattern = RelationshipAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "成为好友时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime friendSinceTime,
            @JsonFormat(pattern = RelationshipAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "最近聊天时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastChatTime,
            @Schema(description = "已读消息序列") Long lastReadSequence
    ) {
    }
}
