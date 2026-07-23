package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.live.mq.LiveDownlinkPublisher;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImPrivateMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 1:1 通话记录消息落库+下发：验证 im-live 自持链路（会话/发号/序号/落库/会话视图/下行）
 * 逐环打通，且回填的 messageId+sequence 与落库、下行一致。
 */
class CallRecordMessageWriterTest {

    private ImBizIdDubboService bizId;
    private ImSessionDubboService session;
    private ImPrivateMessageDubboService privateMsg;
    private ImChatDubboService chat;
    private CallRecordSequenceRedis sequenceRedis;
    private LiveDownlinkPublisher downlink;
    private CallRecordMessageWriter writer;

    @BeforeEach
    void setUp() {
        bizId = mock(ImBizIdDubboService.class);
        session = mock(ImSessionDubboService.class);
        privateMsg = mock(ImPrivateMessageDubboService.class);
        chat = mock(ImChatDubboService.class);
        sequenceRedis = mock(CallRecordSequenceRedis.class);
        downlink = mock(LiveDownlinkPublisher.class);

        writer = new CallRecordMessageWriter(sequenceRedis, downlink);
        ReflectionTestUtils.setField(writer, "bizIdDubboService", bizId);
        ReflectionTestUtils.setField(writer, "sessionDubboService", session);
        ReflectionTestUtils.setField(writer, "privateMessageDubboService", privateMsg);
        ReflectionTestUtils.setField(writer, "chatDubboService", chat);
        ReflectionTestUtils.setField(writer, "groupMessageDubboService", mock(ImGroupMessageDubboService.class));
        ReflectionTestUtils.setField(writer, "groupMemberDubboService", mock(ImGroupMemberDubboService.class));
    }

    @Test
    void writeSingle_persistsWithSharedSeqAndDeliversBothParties() {
        when(session.queryOneBySingleUsers(10001L, 10002L))
                .thenReturn(new ImSessionPo().setSessionId(555L).setChatType((short) 1));
        when(bizId.nextPrivateMessageId()).thenReturn("9001");
        when(sequenceRedis.next(eq(555L), any())).thenReturn(7L);
        when(privateMsg.createIgnoreDuplicateMessageId(any())).thenReturn(true);
        when(chat.incrementChatViewIfExists(any(), anyBoolean())).thenReturn(true); // 视图已存在

        IMSingleMessage dto = IMSingleMessage.builder()
                .fromId("10001")
                .toId("10002")
                .messageType(IMessageType.SINGLE_MESSAGE.getCode())
                .messageContentType(IMessageContentType.CALL_RECORD.getCode())
                .messageTime(1_700_000_000_000L)
                .build();

        writer.writeSingle(dto);

        // 回填一致
        assertThat(dto.getMessageId()).isEqualTo("9001");
        assertThat(dto.getSequence()).isEqualTo(7L);

        // 落库 PO 用共享序号 + 正确会话
        ArgumentCaptor<ImPrivateMessagePo> po = ArgumentCaptor.forClass(ImPrivateMessagePo.class);
        verify(privateMsg).createIgnoreDuplicateMessageId(po.capture());
        assertThat(po.getValue().getSessionId()).isEqualTo(555L);
        assertThat(po.getValue().getSequence()).isEqualTo(7L);
        assertThat(po.getValue().getMessageId()).isEqualTo(9001L);
        assertThat(po.getValue().getMessageContentType()).isEqualTo(IMessageContentType.CALL_RECORD.getCode());

        // 双方各更新一次会话视图（发送方 senderView=true，接收方 false）
        verify(chat).incrementChatViewIfExists(any(), eq(true));
        verify(chat).incrementChatViewIfExists(any(), eq(false));

        // 下发双方
        verify(downlink).push(IMessageType.SINGLE_MESSAGE.getCode(), dto, "10001");
        verify(downlink).push(IMessageType.SINGLE_MESSAGE.getCode(), dto, "10002");
    }

    @Test
    void writeSingle_createsSessionWhenAbsent() {
        when(session.queryOneBySingleUsers(10001L, 10002L)).thenReturn(null);
        when(bizId.nextSessionId()).thenReturn(888L);
        when(session.create(any())).thenReturn(true);
        when(bizId.nextPrivateMessageId()).thenReturn("9002");
        when(sequenceRedis.next(eq(888L), any())).thenReturn(1L);
        when(privateMsg.createIgnoreDuplicateMessageId(any())).thenReturn(true);
        when(chat.incrementChatViewIfExists(any(), anyBoolean())).thenReturn(true);

        IMSingleMessage dto = IMSingleMessage.builder()
                .fromId("10001").toId("10002")
                .messageContentType(IMessageContentType.CALL_RECORD.getCode())
                .messageTime(1_700_000_000_000L)
                .build();

        writer.writeSingle(dto);

        ArgumentCaptor<ImSessionPo> created = ArgumentCaptor.forClass(ImSessionPo.class);
        verify(session).create(created.capture());
        assertThat(created.getValue().getSessionId()).isEqualTo(888L);
        assertThat(created.getValue().getUserAId()).isEqualTo(10001L);
        assertThat(created.getValue().getUserBId()).isEqualTo(10002L);
        assertThat(dto.getSequence()).isEqualTo(1L);
    }
}
