package com.xy.lucky.connect.mq;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.MessageHandler;
import com.xy.lucky.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Kafka 传输实现，默认启用。
 *
 * <p>上行：connect 发送到 im-message / im-live 的 topic。下行：消费属于当前 brokerId 的 topic，
 * topic 命名默认 {@code im.connect.downlink.${brokerId}}，与 Rabbit 的 brokerId 队列保持一一对应。</p>
 */
@Slf4j(topic = LogConstant.Rabbit)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaMessageBrokerService implements MessageBrokerPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MessageHandler messageHandler;

    @Value("${brokerId}")
    private String brokerId;

    @Value("${lucky.im.connect.kafka.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

    @Override
    public CompletableFuture<Boolean> publishConfirmed(String destination, String key, String payload, String correlationId) {
        if (!StringUtils.hasText(destination) || !StringUtils.hasText(payload)) {
            log.warn("Kafka 发布跳过: event=mq.publish action=skip transport=kafka topic={} reason=empty_destination_or_payload",
                    destination);
            return CompletableFuture.completedFuture(false);
        }
        String resolvedKey = StringUtils.hasText(key) ? key : correlationId;
        final String messageKey = StringUtils.hasText(resolvedKey) ? resolvedKey : UUID.randomUUID().toString();
        try {
            return kafkaTemplate.send(destination, messageKey, payload)
                    .orTimeout(Math.max(1000L, confirmTimeoutMs), TimeUnit.MILLISECONDS)
                    .handle((result, ex) -> {
                        if (ex != null) {
                            log.warn("Kafka 发布失败: event=mq.publish action=confirm transport=kafka topic={} key={} payloadSize={} reason={}",
                                    destination, messageKey, payload.length(), ex.toString());
                            return false;
                        }
                        log.debug("Kafka 发布成功: event=mq.publish action=confirm transport=kafka topic={} key={} payloadSize={}",
                                destination, messageKey, payload.length());
                        return true;
                    });
        } catch (Exception e) {
            log.error("Kafka 发布同步异常: event=mq.publish action=send transport=kafka topic={} key={} payloadSize={}",
                    destination, messageKey, payload.length(), e);
            return CompletableFuture.completedFuture(false);
        }
    }

    @Override
    public void publish(String destination, String key, String payload) {
        publishConfirmed(destination, key, payload, null);
    }

    @Override
    public String transport() {
        return "kafka";
    }

    @KafkaListener(
            topics = "${lucky.im.connect.kafka.downlink-topic:im.connect.downlink.${brokerId}}",
            groupId = "${lucky.im.connect.kafka.downlink-group:${brokerId}}",
            concurrency = "${lucky.im.connect.kafka.downlink-concurrency:4}")
    public void handleMessage(String message) {
        log.debug("收到 Kafka 下行消息: event=mq.consume action=receive transport=kafka brokerId={} payloadSize={}",
                brokerId, payloadSize(message));
        messageHandler.handleMessage(message);
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
