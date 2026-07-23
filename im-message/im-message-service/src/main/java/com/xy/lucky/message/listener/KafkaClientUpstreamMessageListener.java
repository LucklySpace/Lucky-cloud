package com.xy.lucky.message.listener;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Kafka 上行入口。Kafka 通过 topic 分区 + key 保证同一会话键有序进入同一分区。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaClientUpstreamMessageListener {

    private final ClientUpstreamMessageListener delegate;

    @KafkaListener(
            topics = "${lucky.im.message.kafka.upstream-topic:im.message.upstream}",
            groupId = "${lucky.im.message.kafka.consumer-group:im-message}",
            concurrency = "${lucky.im.message.kafka.concurrency:4}")
    public void onUpstreamMessage(String body) {
        delegate.handle(body);
    }
}
