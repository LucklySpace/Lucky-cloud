package com.xy.lucky.message.api.json;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.JsonNode;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.message.api.dto.SingleMessageSendDto;


/**
 * 单聊发送请求反序列化：兼容 {@code { message: IMSingleMessage }} 与扁平 IMSingleMessage。
 */
public class SingleMessageSendDtoDeserializer extends ValueDeserializer<SingleMessageSendDto> {

    @Override
    public SingleMessageSendDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws JacksonException {
        JsonNode root = ctxt.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "message");

        SingleMessageSendDto dto = new SingleMessageSendDto();
        dto.setMessage(ctxt.readTreeAsValue(payload, IMSingleMessage.class));
        return dto;
    }
}
