package com.xy.lucky.message.api.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.message.api.dto.MessageActionDto;

import java.io.IOException;

/**
 * 消息操作请求反序列化：兼容 {@code { action: IMessageAction }} 与扁平 IMessageAction。
 */
public class MessageActionDtoDeserializer extends JsonDeserializer<MessageActionDto> {

    @Override
    public MessageActionDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws IOException {
        ObjectMapper mapper = (ObjectMapper) parser.getCodec();
        JsonNode root = mapper.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "action");

        MessageActionDto dto = new MessageActionDto();
        dto.setAction(mapper.treeToValue(payload, IMessageAction.class));
        return dto;
    }
}
