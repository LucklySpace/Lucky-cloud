package com.xy.lucky.message.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 确认人不在请求体里：由网关注入的 X-User-Id 决定，防止替他人 ACK 清空其离线消息。
 */
@Data
@Schema(description = "消息 ACK 请求")
public class MessageAckDto implements Serializable {

    @NotNull(message = "messageId 不能为空")
    @Schema(description = "消息 ID")
    private Long messageId;
}
