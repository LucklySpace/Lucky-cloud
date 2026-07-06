package com.xy.lucky.message.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

@Data
@Schema(description = "消息 ACK 请求")
public class MessageAckDto implements Serializable {

    @NotNull(message = "messageId 不能为空")
    @Schema(description = "消息 ID")
    private Long messageId;

    @NotNull(message = "userId 不能为空")
    @Schema(description = "确认用户 ID")
    private Long userId;
}
