package com.xy.lucky.business.api.dto.chat;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 创建/打开会话请求。
 */
@Data
@Schema(description = "创建会话请求")
public class ChatCreateDto implements Serializable {

    @NotNull(message = "会话类型不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "1000 单聊，1001 群聊", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer chatType;

    @NotNull(message = "发送人ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "接收人ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "对端用户 ID 或群 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;

    @Schema(description = "是否屏蔽，0 否，1 是")
    private Integer isMute;

    @Schema(description = "是否置顶，0 否，1 是")
    private Integer isTop;

    @Schema(description = "增量序列（可选）")
    private Long sequence;
}
