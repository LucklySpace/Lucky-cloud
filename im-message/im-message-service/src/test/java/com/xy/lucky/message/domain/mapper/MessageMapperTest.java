package com.xy.lucky.message.domain.mapper;

import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * 回归测试：确保单聊/群聊消息落库时“接收方/群”字段被正确映射。
 *
 * <p>历史 bug：{@code MessageMapper} 曾用 {@code @Mapping(target="toId"/"groupId", ignore=true)}
 * 忽略这两个字段，且 service 未手动补值，导致落库时 {@code to_id} / {@code group_id} 为 null，
 * 触发 PostgreSQL NOT NULL 约束报错，单聊/群聊消息全部发送失败。
 */
class MessageMapperTest {

    private final MessageMapper mapper = new MessageMapperImpl();

    @Test
    @DisplayName("单聊映射应把 String toId 转为 Long 填充到 toId(to_id)")
    void toImPrivateMessagePoShouldMapToId() {
        IMSingleMessage dto = new IMSingleMessage();
        dto.setFromId("10001");
        dto.setToId("10002");
        dto.setMessageId("675003057976639488");

        ImPrivateMessagePo po = mapper.toImPrivateMessagePo(dto);

        assertEquals(10002L, po.getToId(), "toId 必须映射，否则 to_id 违反非空约束");
        assertEquals(10001L, po.getFromId());
        assertEquals(675003057976639488L, po.getMessageId());
    }

    @Test
    @DisplayName("群聊映射应把 String groupId 转为 Long 填充到 groupId(group_id)")
    void toImGroupPoShouldMapGroupId() {
        IMGroupMessage dto = new IMGroupMessage();
        dto.setFromId("10001");
        dto.setGroupId("20002");
        dto.setMessageId("675003057976639489");

        ImGroupMessagePo po = mapper.toImGroupPo(dto);

        assertEquals(20002L, po.getGroupId(), "groupId 必须映射，否则 group_id 违反非空约束");
        assertEquals(10001L, po.getFromId());
    }

    @Test
    @DisplayName("消息正文跨 Dubbo 边界应映射为 JDK 自然类型")
    void messageBodyShouldMapToNaturalJavaObject() {
        IMSingleMessage dto = new IMSingleMessage();
        dto.setMessageBody(new com.xy.lucky.core.model.IMessage.TextMessageBody()
                .setText("durable-message"));

        ImPrivateMessagePo po = mapper.toImPrivateMessagePo(dto);

        Map<?, ?> message = assertInstanceOf(Map.class, po.getMessage());
        assertEquals("durable-message", message.get("text"));
    }
}
