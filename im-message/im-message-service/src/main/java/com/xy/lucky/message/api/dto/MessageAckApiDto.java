package com.xy.lucky.message.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

@Data
@Schema(description = "消息 ACK 请求")
public class MessageAckApiDto implements Serializable {

    @NotBlank(message = "messageId 不能为空")
    @Schema(description = "消息 ID")
    private String messageId;

    @NotBlank(message = "userId 不能为空")
    @Schema(description = "确认用户 ID")
    private String userId;
}
