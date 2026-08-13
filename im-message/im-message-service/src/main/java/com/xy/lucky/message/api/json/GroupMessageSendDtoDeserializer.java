package com.xy.lucky.message.api.json;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.JsonNode;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.message.api.dto.GroupMessageSendDto;


/**
 * 群聊发送请求反序列化：兼容 {@code { message: IMGroupMessage }} 与扁平 IMGroupMessage。
 */
public class GroupMessageSendDtoDeserializer extends ValueDeserializer<GroupMessageSendDto> {

    @Override
    public GroupMessageSendDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws JacksonException {
        JsonNode root = ctxt.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "message");

        GroupMessageSendDto dto = new GroupMessageSendDto();
        dto.setMessage(ctxt.readTreeAsValue(payload, IMGroupMessage.class));
        return dto;
    }
}
