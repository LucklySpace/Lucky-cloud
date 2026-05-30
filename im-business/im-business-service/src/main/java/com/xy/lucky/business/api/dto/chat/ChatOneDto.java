package com.xy.lucky.business.api.dto.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 单个会话详情查询（GET 查询参数）。
 */
@Data
@Schema(description = "会话详情查询请求")
public class ChatOneDto implements Serializable {

    @NotNull(message = "所有者ID不能为空")
    @Schema(description = "会话所有者用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long ownerId;

    @NotNull(message = "会话ID不能为空")
    @Schema(description = "底层 session 主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sessionId;
}
