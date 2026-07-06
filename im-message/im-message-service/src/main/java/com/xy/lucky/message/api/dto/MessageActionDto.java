package com.xy.lucky.message.api.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.message.api.json.MessageActionDtoDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 消息操作请求（撤回、编辑等）。
 */
@Data
@Schema(description = "消息操作请求")
@JsonDeserialize(using = MessageActionDtoDeserializer.class)
public class MessageActionDto implements Serializable {

    @NotNull(message = "action 不能为空")
    @Valid
    @Schema(description = "操作载荷", requiredMode = Schema.RequiredMode.REQUIRED)
    private IMessageAction action;
}
