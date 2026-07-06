package com.xy.lucky.message.api.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.message.api.dto.GroupMessageSendDto;

import java.io.IOException;

/**
 * 群聊发送请求反序列化：兼容 {@code { message: IMGroupMessage }} 与扁平 IMGroupMessage。
 */
public class GroupMessageSendDtoDeserializer extends JsonDeserializer<GroupMessageSendDto> {

    @Override
    public GroupMessageSendDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws IOException {
        ObjectMapper mapper = (ObjectMapper) parser.getCodec();
        JsonNode root = mapper.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "message");

        GroupMessageSendDto dto = new GroupMessageSendDto();
        dto.setMessage(mapper.treeToValue(payload, IMGroupMessage.class));
        return dto;
    }
}
