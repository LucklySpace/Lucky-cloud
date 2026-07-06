package com.xy.lucky.message.api.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.message.api.json.VideoMessageSendDtoDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 视频通话类消息发送请求。
 */
@Data
@Schema(description = "发送视频消息请求")
@JsonDeserialize(using = VideoMessageSendDtoDeserializer.class)
public class VideoMessageSendDto implements Serializable {

    @NotNull(message = "message 不能为空")
    @Valid
    @Schema(description = "视频消息体", requiredMode = Schema.RequiredMode.REQUIRED)
    private IMVideoMessage message;
}
