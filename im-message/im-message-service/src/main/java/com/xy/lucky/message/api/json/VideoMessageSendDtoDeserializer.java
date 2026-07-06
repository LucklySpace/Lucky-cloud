package com.xy.lucky.message.api.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.message.api.dto.VideoMessageSendDto;

import java.io.IOException;

/**
 * 视频消息发送请求反序列化：兼容包装与扁平两种格式。
 */
public class VideoMessageSendDtoDeserializer extends JsonDeserializer<VideoMessageSendDto> {

    @Override
    public VideoMessageSendDto deserialize(JsonParser parser, DeserializationContext ctxt)
            throws IOException {
        ObjectMapper mapper = (ObjectMapper) parser.getCodec();
        JsonNode root = mapper.readTree(parser);
        JsonNode payload = WrappedPayloadJsonNodes.unwrap(root, "message");

        VideoMessageSendDto dto = new VideoMessageSendDto();
        dto.setMessage(mapper.treeToValue(payload, IMVideoMessage.class));
        return dto;
    }
}
