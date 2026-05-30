package com.xy.lucky.business.api.dto.chat;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 会话已读游标推进请求（多端已读同步与未读数收敛）。
 */
@Data
@Schema(description = "会话已读请求")
public class ChatReadDto implements Serializable {

    @NotNull(message = "发送人ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "接收人ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "对端用户 ID 或群 ID（与 chatType 对应）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;

    @NotNull(message = "会话类型不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "1000 单聊，1001 群聊", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer chatType;

    @Schema(description = "已读到的消息序列号")
    private Long sequence;
}
