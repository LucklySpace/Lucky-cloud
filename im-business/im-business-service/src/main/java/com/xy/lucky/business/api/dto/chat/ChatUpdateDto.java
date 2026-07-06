package com.xy.lucky.business.api.dto.chat;

import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 更新会话设置（置顶、免打扰）请求。
 */
@Data
@Schema(description = "更新会话设置请求")
public class ChatUpdateDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Update.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long ownerId;

    @Schema(description = "会话 ID（与 toId+chatType 二选一）")
    private Long sessionId;

    @Schema(description = "对端用户 ID 或群 ID")
    private Long toId;

    @Schema(description = "1000 单聊，1001 群聊")
    private Integer chatType;

    @Schema(description = "是否屏蔽，0 否，1 是")
    private Integer isMute;

    @Schema(description = "是否置顶，0 否，1 是")
    private Integer isTop;
}
