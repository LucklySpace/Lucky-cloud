package com.xy.lucky.push.listener;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Kafka 离线推送入口（{@code lucky.im.mq.type=kafka}，默认启用）。
 *
 * <p>补齐 kafka 传输下的消费端：上游 im-message 在 kafka transport 下把离线推送事件发到
 * {@code im.push.offline} topic，此前主干只有 {@code OfflinePushEventListener}（Rabbit），
 * 导致 kafka 模式离线推送静默全丢（P0，见 docs/test/backend/im-push.md PUSH-036）。</p>
 *
 * <p>与 Rabbit 入口共用 {@link OfflinePushEventHandler} 语义：脏数据丢弃；入队失败抛异常 →
 * 容器默认错误处理器（{@code DefaultErrorHandler}）重试后跳过该条，避免毒消息永久阻塞分区。
 * 门控与发布方 {@code KafkaMessageBrokerPublisher} 完全对称，二者由同一 {@code LUCKY_IM_MQ_TYPE} 决定。</p>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaOfflinePushEventListener {

    private final OfflinePushEventHandler offlinePushEventHandler;

    @KafkaListener(
            topics = "${lucky.im.push.kafka.offline-topic:im.push.offline}",
            groupId = "${lucky.im.push.kafka.consumer-group:im-push}",
            concurrency = "${lucky.im.push.kafka.concurrency:2}")
    public void onMessage(String payload) {
        offlinePushEventHandler.handle(payload);
    }
}
