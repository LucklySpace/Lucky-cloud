package com.xy.lucky.message.controller;

import com.xy.lucky.message.api.dto.MessageAckDto;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.message.service.MessageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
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

    @InjectMocks
    private MessageController controller;

    @Test
    void replayShouldUseGatewayInjectedUserId() {
        controller.replayOfflineMessages("10001");

        verify(messageService).replayOfflineMessages("10001");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void replayShouldRejectWhenUserHeaderMissing(String header) {
        assertThatThrownBy(() -> controller.replayOfflineMessages(header))
                .isInstanceOf(MessageException.class)
                .hasMessageContaining("网关鉴权");

        verifyNoInteractions(messageService);
    }

    @Test
    void ackShouldUseGatewayInjectedUserIdNotRequestBody() {
        MessageAckDto request = new MessageAckDto();
        request.setMessageId(9001L);

        controller.acknowledge(request, "10001");

        verify(messageService).acknowledge("9001", "10001");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void ackShouldRejectWhenUserHeaderMissing(String header) {
        MessageAckDto request = new MessageAckDto();
        request.setMessageId(9001L);

        assertThatThrownBy(() -> controller.acknowledge(request, header))
                .isInstanceOf(MessageException.class);

        verifyNoInteractions(messageService);
    }

    /** ACK 请求体不再携带 userId，防止被重新引入成越权入口。 */
    @Test
    void ackDtoShouldNotExposeUserIdField() {
        assertThat(MessageAckDto.class.getDeclaredFields())
                .noneMatch(f -> "userId".equals(f.getName()));
    }
}
