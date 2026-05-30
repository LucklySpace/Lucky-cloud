package com.xy.lucky.message.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

@Data
@Schema(description = "离线消息补发请求")
public class MessageReplayApiDto implements Serializable {

    @NotBlank(message = "userId 不能为空")
    @Schema(description = "用户 ID")
    private String userId;
}
