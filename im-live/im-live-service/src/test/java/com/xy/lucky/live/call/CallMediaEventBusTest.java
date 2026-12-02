package com.xy.lucky.live.call;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Kafka 回环总线：key=roomId 同分区保序；异步发送失败在回调记 WARN、不吞也不阻断媒体面。 */
@ExtendWith(MockitoExtension.class)
class CallMediaEventBusTest {

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void publish_keyedByRoomId_andAsyncFailureDoesNotThrow() {
        CallMediaEventBus.KafkaBus bus = new CallMediaEventBus.KafkaBus(kafkaTemplate, "im.live.upstream");
        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        when(kafkaTemplate.send(eq("im.live.upstream"), eq("call-p2p-video-abc"), anyString())).thenReturn(failed);

        assertThatCode(() -> bus.mediaLeft("call-p2p-video-abc", "10001", "disconnect")).doesNotThrowAnyException();
        assertThatCode(() -> failed.completeExceptionally(new IllegalStateException("broker down")))
                .doesNotThrowAnyException();

        verify(kafkaTemplate).send(eq("im.live.upstream"), eq("call-p2p-video-abc"),
                contains("\"code\":" + CallMediaEventBus.CODE_MEDIA_LEFT));
        assertThat(failed).isCompletedExceptionally();
    }
}
