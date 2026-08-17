package com.xy.lucky.push.listener;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * PUSH-036 守卫（docs/test/backend/im-push.md §5）：钉住「传输模式 × 是否存在对应消费端」。
 *
 * <p>此前主干只有 Rabbit 消费端，kafka 传输下 im-message 发到 topic {@code im.push.offline} 无人消费、
 * 离线推送静默全丢。这里同时锁死三件事，防止该 P0 悄悄复发：</p>
 * <ol>
 *   <li>Kafka 入口消费 {@code im.push.offline}，并把载荷转交共用的 {@link OfflinePushEventHandler}
 *       （即走同一 enqueueOffline 去重/落库/重试链路）；</li>
 *   <li>Kafka 入口按 {@code lucky.im.mq.type=kafka} 且 matchIfMissing 默认启用——与发布方
 *       {@code KafkaMessageBrokerPublisher} 门控对称；</li>
 *   <li>Rabbit 入口按 {@code lucky.im.mq.type=rabbitmq} 启用——两个消费端互斥，任一传输模式下恰有一个在消费。</li>
 * </ol>
 */
class KafkaOfflinePushEventListenerTest {

    @Test
    void delegatesToSharedHandler_soKafkaPathRunsSameEnqueueChain() throws Exception {
        OfflinePushEventHandler handler = mock(OfflinePushEventHandler.class);
        KafkaOfflinePushEventListener listener = new KafkaOfflinePushEventListener(handler);

        listener.onMessage("payload-json");

        verify(handler).handle("payload-json");
    }

    @Test
    void kafkaListenerConsumesOfflineTopicAndBoundedConcurrency() throws Exception {
        Method onMessage = KafkaOfflinePushEventListener.class.getMethod("onMessage", String.class);
        KafkaListener annotation = onMessage.getAnnotation(KafkaListener.class);

        assertThat(annotation).as("Kafka 消费端必须存在，否则 kafka 传输离线推送无人消费").isNotNull();
        assertThat(annotation.topics()).hasSize(1);
        assertThat(annotation.topics()[0])
                .as("必须与发布方 offline-topic 同值，否则消息投递到无人监听的 topic")
                .contains("im.push.offline");
        assertThat(annotation.groupId()).contains("im-push");
        assertThat(annotation.concurrency()).contains("concurrency");
    }

    @Test
    void kafkaEntryActiveByDefault_matchesPublisherGating() {
        ConditionalOnProperty condition = KafkaOfflinePushEventListener.class.getAnnotation(ConditionalOnProperty.class);

        assertThat(condition).isNotNull();
        assertThat(condition.prefix()).isEqualTo("lucky.im.mq");
        assertThat(condition.name()).containsExactly("type");
        assertThat(condition.havingValue()).isEqualTo("kafka");
        assertThat(condition.matchIfMissing())
                .as("默认（未显式配置）即 kafka，与 im-message 发布方 matchIfMissing=true 一致")
                .isTrue();
    }

    @Test
    void rabbitEntryGatedOnRabbitmq_soExactlyOneConsumerActive() {
        ConditionalOnProperty condition = OfflinePushEventListener.class.getAnnotation(ConditionalOnProperty.class);

        assertThat(condition).as("Rabbit 入口必须被门控，否则 kafka 模式下两个消费端并存").isNotNull();
        assertThat(condition.prefix()).isEqualTo("lucky.im.mq");
        assertThat(condition.name()).containsExactly("type");
        assertThat(condition.havingValue()).isEqualTo("rabbitmq");
        assertThat(condition.matchIfMissing())
                .as("Rabbit 入口不得在缺省时启用，缺省属于 kafka")
                .isFalse();
    }
}
