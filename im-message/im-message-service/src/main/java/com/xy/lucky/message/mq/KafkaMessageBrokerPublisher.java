package com.xy.lucky.message.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaMessageBrokerPublisher implements MessageBrokerPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    @Qualifier("scheduledExecutor")
    private final ScheduledExecutorService scheduledExecutor;

    @Value("${lucky.im.message.kafka.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

    @Value("${lucky.im.connect.kafka.downlink-topic-prefix:im.connect.downlink.}")
    private String connectDownlinkTopicPrefix;

    @Override
    public CompletableFuture<BrokerPublishResult> publishConfirmed(String destination, String key, String payload, String correlationId) {
        if (!StringUtils.hasText(destination) || !StringUtils.hasText(payload)) {
            return CompletableFuture.completedFuture(BrokerPublishResult.retryableFailure("empty destination or payload"));
        }
        String resolvedKey = StringUtils.hasText(key) ? key : correlationId;
        final String messageKey = StringUtils.hasText(resolvedKey) ? resolvedKey : UUID.randomUUID().toString();
        try {
            return kafkaTemplate.send(destination, messageKey, payload)
                    .orTimeout(Math.max(1000L, confirmTimeoutMs), TimeUnit.MILLISECONDS)
                    .handle((result, ex) -> ex == null
                            ? BrokerPublishResult.ok()
                            : BrokerPublishResult.retryableFailure(ex.getMessage()));
        } catch (Exception e) {
            return CompletableFuture.completedFuture(BrokerPublishResult.retryableFailure(e.getMessage()));
        }
    }

    @Override
    public void publish(String destination, String key, String payload) {
        publishConfirmed(destination, key, payload, null).thenAccept(result -> {
            if (!result.success()) {
                log.warn("Kafka 消息发布失败: topic={}, reason={}", destination, result.reason());
            }
        });
    }

    @Override
    public void publishDelayed(String destination, String key, String payload, long delayMs) {
        scheduledExecutor.schedule(() -> publish(destination, key, payload),
                Math.max(1000L, delayMs), TimeUnit.MILLISECONDS);
    }

    @Override
    public String connectDownlinkDestination(String brokerId) {
        return connectDownlinkTopicPrefix + brokerId;
    }

    @Override
    public String transport() {
        return "kafka";
    }
}
