package com.xy.lucky.message.api.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.message.api.dto.SingleMessageSendDto;

import java.io.IOException;

/**
 * 单聊发送请求反序列化：兼容 {@code { message: IMSingleMessage }} 与扁平 IMSingleMessage。
 */
public class SingleMessageSendDtoDeserializer extends JsonDeserializer<SingleMessageSendDto> {

    @Override
    public SingleMessageSendDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws IOException {
        ObjectMapper mapper = (ObjectMapper) parser.getCodec();
        JsonNode root = mapper.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "message");

        SingleMessageSendDto dto = new SingleMessageSendDto();
        dto.setMessage(mapper.treeToValue(payload, IMSingleMessage.class));
        return dto;
    }
}
