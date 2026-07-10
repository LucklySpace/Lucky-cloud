package com.xy.lucky.message.api.dto;

import com.xy.lucky.message.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 消息历史增量拉取查询。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "消息历史查询请求")
public class MessageHistoryQueryDto implements Serializable {

    @NotNull(message = "会话类型不能为空", groups = {ValidationGroups.Query.class})
    @Schema(description = "1 单聊 2 群聊", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer chatType;

    @NotNull(message = "会话ID不能为空", groups = {ValidationGroups.Query.class})
    @Schema(description = "会话 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sessionId;

    @NotNull(message = "用户ID不能为空", groups = {ValidationGroups.Query.class})
    @Schema(description = "请求用户 ID（用于鉴权校验，确保用户为会话参与者）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @Schema(description = "最小消息序列（增量）")
    private Long minSequence;

    @Schema(description = "拉取条数上限")
    private Integer limit;
}
