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
            log.warn("Kafka 发布跳过: event=message.mq action=publish transport=kafka status=skipped topic={} reason=empty_destination_or_payload",
                    destination);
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
            log.error("Kafka 发布提交异常: event=message.mq action=publish transport=kafka status=failed topic={} key={} payloadSize={} reason={}",
                    destination, messageKey, payload.length(), e.getMessage(), e);
            return CompletableFuture.completedFuture(BrokerPublishResult.retryableFailure(e.getMessage()));
        }
    }

    @Override
    public void publish(String destination, String key, String payload) {
        publishConfirmed(destination, key, payload, null).thenAccept(result -> {
            if (!result.success()) {
                log.warn("Kafka 发布确认失败: event=message.mq action=publish transport=kafka status=failed topic={} key={} reason={}",
                        destination, key, result.reason());
            } else {
                log.debug("Kafka 发布确认成功: event=message.mq action=publish transport=kafka status=success topic={} key={} payloadSize={}",
                        destination, key, payload == null ? 0 : payload.length());
            }
        });
    }

    @Override
    public void publishDelayed(String destination, String key, String payload, long delayMs) {
        scheduledExecutor.schedule(() -> publish(destination, key, payload),
                Math.max(1000L, delayMs), TimeUnit.MILLISECONDS);
        log.debug("Kafka 延迟发布已调度: event=message.mq action=publish-delayed transport=kafka status=scheduled topic={} key={} delayMs={}",
                destination, key, Math.max(1000L, delayMs));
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
