package com.xy.lucky.push.listener;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushPriority;
import com.xy.lucky.utils.json.JacksonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Rabbit / Kafka 两个入口共用这一份语义，钉住三条不变量：
 * <b>上游真实线格式能解析</b>（producer↔consumer 契约，正是 kafka 无消费端 P0 的核心）、
 * <b>脏数据静默丢弃</b>、<b>入队失败必须抛出让容器重试</b>。
 *
 * <p>第一条刻意用发布方同一条序列化路径 {@link JacksonUtils#toJSONString} 产出线格式再喂给消费端，
 * 而非手写 JSON 字面量——这样 Duration(ttl) 序列化为秒数、枚举按名等细节由真实 producer 决定，
 * 与记忆 im-outbox-payload-null（Duration 序列化曾吞成 null）呼应。</p>
 */
class OfflinePushEventHandlerTest {

    private PushTaskService pushTaskService;
    private OfflinePushEventHandler handler;

    @BeforeEach
    void setUp() {
        pushTaskService = mock(PushTaskService.class);
        handler = new OfflinePushEventHandler(new ObjectMapper(), pushTaskService);
    }

    /** 复刻 im-message DefaultOfflinePushService.buildCommand 的产物形状。 */
    private OfflinePushCommand realisticCommand() {
        OfflinePushCommand command = new OfflinePushCommand();
        command.setReceiverIds(List.of("u1", "u2"));
        command.setMessageId("1001");
        command.setEnvelopeCode(1002);
        command.setCategory(PushCategory.CALL);
        command.setPriority(PushPriority.HIGH);
        command.setSenderId("9001");
        command.setSessionId("2001");
        command.setCollapseKey("2001");
        command.setTtl(Duration.ofHours(24));
        command.setData(Map.of("sessionId", "2001", "messageId", "1001", "envelopeCode", "1002"));
        return command;
    }

    @Test
    void parsesRealProducerWireFormatAndEnqueues() {
        // 用发布方同一条序列化路径产出线格式（ttl 会被写成秒数 86400.0）
        String wire = JacksonUtils.toJSONString(realisticCommand());
        assertThat(wire).as("前置：发布方序列化不得吞成 null").isNotNull();

        handler.handle(wire);

        ArgumentCaptor<OfflinePushCommand> captor = ArgumentCaptor.forClass(OfflinePushCommand.class);
        verify(pushTaskService).enqueueOffline(captor.capture());
        OfflinePushCommand decoded = captor.getValue();
        assertThat(decoded.getReceiverIds()).containsExactly("u1", "u2");
        assertThat(decoded.getMessageId()).isEqualTo("1001");
        assertThat(decoded.getEnvelopeCode()).isEqualTo(1002);
        assertThat(decoded.getCategory()).isEqualTo(PushCategory.CALL);
        // Duration 线格式（秒数）能被还原回 24h，正是 kafka 路径此前静默丢失、无人验证的部分
        assertThat(decoded.getTtl()).isEqualTo(Duration.ofHours(24));
    }

    @Test
    void dropsBlankAndDirtyPayloadSilently() {
        handler.handle(null);
        handler.handle("  ");
        handler.handle("{not-json");

        verifyNoInteractions(pushTaskService);
    }

    @Test
    void rethrowsWhenEnqueueFailsSoContainerRetries() {
        doThrow(new RuntimeException("db down")).when(pushTaskService).enqueueOffline(any());

        assertThatThrownBy(() -> handler.handle("{\"receiverIds\":[\"u1\"],\"messageId\":\"1001\"}"))
                .isInstanceOf(IllegalStateException.class);
    }
}
