package com.xy.lucky.business.api.dto.chat;

import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 清空会话聊天记录（用户维度：清零未读并推进已读游标，不删除服务端消息存档）。
 */
@Data
@Schema(description = "清空会话聊天记录请求")
public class ChatClearDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Update.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long ownerId;

    @Schema(description = "会话 ID（与 toId+chatType 二选一）")
    private Long sessionId;

    @Schema(description = "对端用户 ID 或群 ID")
    private Long toId;

    @Schema(description = "1000 单聊，1001 群聊")
    private Integer chatType;
}
