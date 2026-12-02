package com.xy.lucky.message.controller;

import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.message.api.dto.MessageAckDto;
import com.xy.lucky.message.api.dto.SingleMessageSendDto;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.message.service.MessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 身份取自网关注入的 X-User-Id，不接受请求体传入——否则任何持有合法令牌的调用方
 * 都能 claim 他人的离线消息（补发）或删除他人的离线记录（ACK）。
 */
@ExtendWith(MockitoExtension.class)
class MessageControllerTest {

    @Mock
    private MessageService messageService;

    private MessageController controller;

    @BeforeEach
    void setUp() {
        // 控制器把阻塞工作 offload 到虚拟线程调度器；测试用直接执行的 Executor + block() 保持同步断言语义。
        controller = new MessageController(messageService, Runnable::run);
    }

    @Test
    void sendSingleShouldAllowWhenGatewayUserMatchesFromId() {
        SingleMessageSendDto request = singleMessageRequest("10001", "10002");

        controller.sendSingleMessage(request, "10001").block();

        verify(messageService).sendSingleMessage(request.getMessage());
    }

    @Test
    void sendSingleShouldRejectWhenGatewayUserDiffersFromFromId() {
        SingleMessageSendDto request = singleMessageRequest("10002", "10001");

        assertThatThrownBy(() -> controller.sendSingleMessage(request, "10001").block())
                .isInstanceOf(MessageException.class)
                .hasMessageContaining("当前登录用户不一致");

        verifyNoInteractions(messageService);
    }

    @Test
    void replayShouldUseGatewayInjectedUserId() {
        controller.replayOfflineMessages("10001", null).block();

        verify(messageService).replayOfflineMessages("10001");
        verify(messageService, org.mockito.Mockito.never())
                .replayForDevice(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void replayWithDeviceTypeAlsoTriggersPerDeviceReplay() {
        controller.replayOfflineMessages("10001", "mac").block();

        // per-user 补投仍是权威主链路
        verify(messageService).replayOfflineMessages("10001");
        // 带 deviceType 时额外触发 per-device 「按槽推」
        verify(messageService).replayForDevice("10001", "mac");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void replayShouldRejectWhenUserHeaderMissing(String header) {
        assertThatThrownBy(() -> controller.replayOfflineMessages(header, null).block())
                .isInstanceOf(MessageException.class)
                .hasMessageContaining("网关鉴权");

        verifyNoInteractions(messageService);
    }

    @Test
    void ackShouldUseGatewayInjectedUserIdNotRequestBody() {
        MessageAckDto request = new MessageAckDto();
        request.setMessageId(9001L);

        controller.acknowledge(request, "10001").block();

        verify(messageService).acknowledge("9001", "10001");
        // 不带 deviceType → 不触发 per-device ACK
        verify(messageService, org.mockito.Mockito.never())
                .acknowledgeForDevice(org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void ackWithDeviceTypeAlsoAcknowledgesPerDeviceSlot() {
        MessageAckDto request = new MessageAckDto();
        request.setMessageId(9001L);
        request.setDeviceType("mac");

        controller.acknowledge(request, "10001").block();

        // per-user ACK 仍是权威（现状不变）
        verify(messageService).acknowledge("9001", "10001");
        // 带 deviceType 时额外从对应设备槽队列删除，让 per-device 队列自清
        verify(messageService).acknowledgeForDevice("9001", "10001", "mac");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void ackShouldRejectWhenUserHeaderMissing(String header) {
        MessageAckDto request = new MessageAckDto();
        request.setMessageId(9001L);

        assertThatThrownBy(() -> controller.acknowledge(request, header).block())
                .isInstanceOf(MessageException.class);

        verifyNoInteractions(messageService);
    }

    /** ACK 请求体不再携带 userId，防止被重新引入成越权入口。 */
    @Test
    void ackDtoShouldNotExposeUserIdField() {
        assertThat(MessageAckDto.class.getDeclaredFields())
                .noneMatch(f -> "userId".equals(f.getName()));
    }

    private static SingleMessageSendDto singleMessageRequest(String fromId, String toId) {
        SingleMessageSendDto request = new SingleMessageSendDto();
        IMSingleMessage message = new IMSingleMessage();
        message.setToId(toId);
        message.setFromId(fromId);
        message.setMessageId("1");
        message.setMessageTempId("tmp-1");
        message.setMessageContentType(1);
        message.setMessageBody(new com.xy.lucky.core.model.IMessage.TextMessageBody().setText("hello"));
        request.setMessage(message);
        return request;
    }
}
