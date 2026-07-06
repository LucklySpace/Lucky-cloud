package com.xy.lucky.message.api.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.message.api.json.SingleMessageSendDtoDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 单聊消息发送请求。
 */
@Data
@Schema(description = "发送单聊消息请求")
@JsonDeserialize(using = SingleMessageSendDtoDeserializer.class)
public class SingleMessageSendDto implements Serializable {

    @NotNull(message = "message 不能为空")
    @Valid
    @Schema(description = "单聊消息体", requiredMode = Schema.RequiredMode.REQUIRED)
    private IMSingleMessage message;
}
