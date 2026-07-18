package com.xy.lucky.core.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link IMessage#getMessageBody()} 用 {@code messageContentType} 做多态类型 id
 * （{@code @JsonTypeInfo(EXTERNAL_PROPERTY)}）。**未在 @JsonSubTypes 注册的 code 会让整条上行消息
 * 反序列化失败并被静默丢弃** —— 这个坑很隐蔽：客户端照常发送、服务端毫无业务日志，功能就是不生效。
 * 曾因此让「正在输入(457)」在两端全哑。新增内容类型时务必在此补一条用例。
 */
class IMessageBodySubTypeTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void typingActionShouldDeserializeToTypingBody() throws Exception {
        String json = """
                {
                  "fromId": "u1",
                  "toId": "u2",
                  "messageType": 1006,
                  "messageContentType": 457,
                  "messageBody": { "typing": true }
                }
                """;

        IMessageAction action = mapper.readValue(json, IMessageAction.class);

        assertThat(action.getMessageContentType()).isEqualTo(457);
        assertThat(action.getMessageBody()).isInstanceOf(IMessage.TypingMessageBody.class);
        assertThat(((IMessage.TypingMessageBody) action.getMessageBody()).getTyping()).isTrue();
    }

    @Test
    void recallActionShouldStillDeserializeToRecallBody() throws Exception {
        String json = """
                {
                  "fromId": "u1",
                  "toId": "u2",
                  "messageType": 1006,
                  "messageContentType": 453,
                  "messageBody": { "messageId": "123", "operatorId": "u1" }
                }
                """;

        IMessageAction action = mapper.readValue(json, IMessageAction.class);

        assertThat(action.getMessageBody()).isInstanceOf(IMessage.RecallMessageBody.class);
    }

    /** 回归护栏：typing 的上行 JSON 必须能被解出来，解不出来功能就静默失效。 */
    @Test
    void typingActionShouldNotThrowOnDeserialize() {
        String json = """
                {"fromId":"u1","toId":"u2","messageType":1006,
                 "messageContentType":457,"messageBody":{"typing":true}}
                """;

        assertThatCode(() -> mapper.readValue(json, IMessageAction.class))
                .doesNotThrowAnyException();
    }
}
