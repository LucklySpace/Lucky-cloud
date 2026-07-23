package com.xy.lucky.system.function.relationship.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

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

    @Schema(description = "批量删除好友关系记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
