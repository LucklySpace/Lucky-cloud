package com.xy.lucky.message.listener;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.domain.dto.SendFailureNotice;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.utils.json.JacksonUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

        assertThatThrownBy(() -> listener.handle(JacksonUtils.toJSONString(wrap)))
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

    /**
     * 业务拒绝（GlobalException 子类，如禁言）是确定性结果：回推 SEND_FAILED 后不再 rethrow，
     * 否则容器把同一条上行重投 N 次、发送方收到 N 次同 requestId 的失败信令。
     */
    @Test
    void businessRejectionShouldNotifySenderWithoutRethrow() {
        doThrow(new MessageException(ResultCode.MSG_CHAT_MUTED, "当前会话已被禁言"))
                .when(messageService).sendSingleMessage(any());

        IMessageWrap<Object> wrap = IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId("req-muted-1")
                .metadata(Map.of("fromId", "1001"))
                .data(Map.of("toId", "1002"))
                .build();

        assertThatCode(() -> listener.handle(JacksonUtils.toJSONString(wrap))).doesNotThrowAnyException();

        ArgumentCaptor<SendFailureNotice> noticeCaptor = ArgumentCaptor.forClass(SendFailureNotice.class);
        verify(messageLifecycleOrchestrator).pushRealtimeToUser(
                eq(IMessageType.SEND_FAILED.getCode()), noticeCaptor.capture(), eq("1001"));
        assertThat(noticeCaptor.getValue().requestId()).isEqualTo("req-muted-1");
        assertThat(noticeCaptor.getValue().reason()).isEqualTo("当前会话已被禁言");
    }

    @Test
    void ackWithoutSenderShouldBeIgnored() {
        IMessageWrap<Object> wrap = IMessageWrap.builder()
                .code(IMessageType.ACK.getCode())
                .requestId("req-ack-2")
                .data(Map.of("messageId", "9002"))
                .build();

        listener.handle(JacksonUtils.toJSONString(wrap));

        verifyNoInteractions(messageService, messageLifecycleOrchestrator);
    }

    /**
     * 亲和开启时本监听器只订阅老单队列，收到消息即说明 connect 侧未分区投递 → 保序静默失效，必须告警。
     */
    @Nested
    class OrderingDegradedDetection {

        private ListAppender<ILoggingEvent> appender;
        private Logger logger;

        @BeforeEach
        void attachAppender() {
            logger = (Logger) LoggerFactory.getLogger(ClientUpstreamMessageListener.class);
            appender = new ListAppender<>();
            appender.start();
            logger.addAppender(appender);
        }

        @AfterEach
        void detachAppender() {
            logger.detachAppender(appender);
        }

        private String ping() {
            return JacksonUtils.toJSONString(IMessageWrap.builder()
                    .code(IMessageType.ACK.getCode())
                    .requestId("req-degraded")
                    .build());
        }

        private long warnCount() {
            return appender.list.stream()
                    .filter(e -> e.getLevel() == Level.WARN)
                    .filter(e -> e.getFormattedMessage().contains("上行保序已降级"))
                    .count();
        }

        @Test
        void shouldWarnWhenAffinityEnabledButUpstreamNotPartitioned() {
            ReflectionTestUtils.setField(listener, "partitionAffinityEnabled", true);

            listener.onUpstreamMessage(ping());

            assertThat(warnCount()).isEqualTo(1);
        }

        @Test
        void shouldNotWarnWhenAffinityDisabled() {
            ReflectionTestUtils.setField(listener, "partitionAffinityEnabled", false);

            listener.onUpstreamMessage(ping());

            assertThat(warnCount()).isZero();
        }

        // 告警按 60s 限流，否则每条上行都打一行，日志会被刷爆
        @Test
        void shouldThrottleRepeatedWarnings() {
            ReflectionTestUtils.setField(listener, "partitionAffinityEnabled", true);

            listener.onUpstreamMessage(ping());
            listener.onUpstreamMessage(ping());
            listener.onUpstreamMessage(ping());

            assertThat(warnCount()).isEqualTo(1);
        }
    }
}
