package com.xy.lucky.message.listener;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.message.domain.dto.SendFailureNotice;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.utils.json.JacksonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class ClientUpstreamMessageListenerTest {

    @Mock
    private MessageService messageService;
    @Mock
    private MessageLifecycleOrchestrator messageLifecycleOrchestrator;

    private ClientUpstreamMessageListener listener;

    @BeforeEach
    void setUp() {
        listener = new ClientUpstreamMessageListener(messageService, messageLifecycleOrchestrator);
        listener.initHandlers();
    }

    @Test
    void ackFailureShouldNotifySenderWithRequestId() {
        doThrow(new IllegalStateException("ack write failed"))
                .when(messageService).acknowledge("9001", "1001");

        IMessageWrap<Object> wrap = IMessageWrap.builder()
                .code(IMessageType.ACK.getCode())
                .requestId("req-ack-1")
                .metadata(Map.of("fromId", "1001"))
                .data(Map.of("messageId", "9001"))
                .build();

        assertThatThrownBy(() -> listener.onUpstreamMessage(JacksonUtils.toJSONString(wrap)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("ack write failed");

        ArgumentCaptor<SendFailureNotice> noticeCaptor = ArgumentCaptor.forClass(SendFailureNotice.class);
        verify(messageLifecycleOrchestrator).pushRealtimeToUser(
                eq(IMessageType.SEND_FAILED.getCode()),
                noticeCaptor.capture(),
                eq("1001")
        );
        SendFailureNotice notice = noticeCaptor.getValue();
        assertThat(notice.requestId()).isEqualTo("req-ack-1");
        assertThat(notice.originalCode()).isEqualTo(IMessageType.ACK.getCode());
        assertThat(notice.reason()).isEqualTo("ack write failed");
        assertThat(notice.timestamp()).isPositive();
    }

    @Test
    void ackWithoutSenderShouldBeIgnored() {
        IMessageWrap<Object> wrap = IMessageWrap.builder()
                .code(IMessageType.ACK.getCode())
                .requestId("req-ack-2")
                .data(Map.of("messageId", "9002"))
                .build();

        listener.onUpstreamMessage(JacksonUtils.toJSONString(wrap));

        verifyNoInteractions(messageService, messageLifecycleOrchestrator);
    }
}
