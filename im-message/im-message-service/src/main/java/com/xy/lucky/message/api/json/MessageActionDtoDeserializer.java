package com.xy.lucky.message.api.json;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.JsonNode;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.message.api.dto.MessageActionDto;


/**
 * 消息操作请求反序列化：兼容 {@code { action: IMessageAction }} 与扁平 IMessageAction。
 */
public class MessageActionDtoDeserializer extends ValueDeserializer<MessageActionDto> {

    @Override
    public MessageActionDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws JacksonException {
        JsonNode root = ctxt.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "action");

        MessageActionDto dto = new MessageActionDto();
        dto.setAction(ctxt.readTreeAsValue(payload, IMessageAction.class));
        return dto;
    }
}
