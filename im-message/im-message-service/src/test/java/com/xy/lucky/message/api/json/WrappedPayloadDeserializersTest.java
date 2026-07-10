package com.xy.lucky.message.api.json;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.message.api.dto.MessageActionDto;
import com.xy.lucky.message.api.dto.SingleMessageSendDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class WrappedPayloadDeserializersTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void singleMessageSendDtoShouldAcceptWrappedPayload() throws Exception {
        String json = """
                {
                  "message": {
                    "fromId": "1",
                    "toId": "2",
                    "messageTempId": "temp-1",
                    "messageContentType": 1,
                    "messageTime": 1710000000000,
                    "messageBody": { "text": "hello" }
                  }
                }
                """;

        SingleMessageSendDto dto = objectMapper.readValue(json, SingleMessageSendDto.class);

        assertNotNull(dto.getMessage());
        assertEquals("1", dto.getMessage().getFromId());
        assertEquals("2", dto.getMessage().getToId());
    }

    @Test
    void singleMessageSendDtoShouldAcceptFlatPayload() throws Exception {
        String json = """
                {
                  "fromId": "1",
                  "toId": "2",
                  "messageTempId": "temp-1",
                  "messageContentType": 1,
                  "messageTime": 1710000000000,
                  "messageBody": { "text": "hello" }
                }
                """;

        SingleMessageSendDto dto = objectMapper.readValue(json, SingleMessageSendDto.class);

        assertNotNull(dto.getMessage());
        assertEquals("1", dto.getMessage().getFromId());
    }

    @Test
    void messageActionDtoShouldAcceptWrappedPayload() throws Exception {
        String json = """
                {
                  "action": {
                    "fromId": "1",
                    "toId": "2",
                    "messageTempId": "temp-1",
                    "messageTime": 1710000000000,
                    "messageType": 1006,
                    "messageContentType": 453,
                    "messageBody": {
                      "messageId": "mid-1",
                      "operatorId": "1",
                      "recallTime": 1710000000000,
                      "chatType": 1000
                    }
                  }
                }
                """;

        MessageActionDto dto = objectMapper.readValue(json, MessageActionDto.class);

        assertNotNull(dto.getAction());
        assertEquals("2", dto.getAction().getToId());
        assertEquals(1006, dto.getAction().getMessageType());
        assertEquals("mid-1", ((com.xy.lucky.core.model.IMessage.RecallMessageBody) dto.getAction().getMessageBody()).getMessageId());
    }
}
