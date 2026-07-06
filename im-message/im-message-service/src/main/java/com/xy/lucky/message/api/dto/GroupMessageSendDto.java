package com.xy.lucky.message.api.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.message.api.json.GroupMessageSendDtoDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 群聊消息发送请求（包装核心协议对象，便于统一校验与扩展元数据字段）。
 */
@Data
@Schema(description = "发送群聊消息请求")
@JsonDeserialize(using = GroupMessageSendDtoDeserializer.class)
public class GroupMessageSendDto implements Serializable {

    @NotNull(message = "message 不能为空")
    @Valid
    @Schema(description = "群聊消息体", requiredMode = Schema.RequiredMode.REQUIRED)
    private IMGroupMessage message;
}
