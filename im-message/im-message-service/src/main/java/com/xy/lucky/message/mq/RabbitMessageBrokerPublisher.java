package com.xy.lucky.message.mq;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.mq.rabbit.core.RabbitTemplateFactory;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class RabbitMessageBrokerPublisher implements MessageBrokerPublisher {

    private final RabbitTemplateFactory rabbitTemplateFactory;

    @Value("${lucky.im.message.dispatch.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

    private RabbitTemplate rabbitTemplate;

    @PostConstruct
    void init() {
        rabbitTemplate = rabbitTemplateFactory.createRabbitTemplate(this::logUnexpectedConfirm, this::logReturn);
    }

    @Override
    public CompletableFuture<BrokerPublishResult> publishConfirmed(String destination, String key, String payload, String correlationId) {
        if (!StringUtils.hasText(destination) || !StringUtils.hasText(payload)) {
            return CompletableFuture.completedFuture(BrokerPublishResult.retryableFailure("empty destination or payload"));
        }
        CorrelationData correlationData = new CorrelationData(StringUtils.hasText(correlationId) ? correlationId : UUID.randomUUID().toString());
        try {
            rabbitTemplate.convertAndSend(IMConstant.MQ_EXCHANGE_NAME, destination, payload, correlationData);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(BrokerPublishResult.retryableFailure(e.getMessage()));
        }
        return correlationData.getFuture()
                .orTimeout(Math.max(1000L, confirmTimeoutMs), TimeUnit.MILLISECONDS)
                .handle((confirm, ex) -> {
                    if (ex != null) {
                        return BrokerPublishResult.retryableFailure("broker confirm timeout: " + ex);
                    }
                    ReturnedMessage returned = correlationData.getReturned();
                    if (returned != null) {
                        return BrokerPublishResult.unroutable(returned.getReplyText());
                    }
                    if (confirm != null && confirm.isAck()) {
                        return BrokerPublishResult.ok();
                    }
                    return BrokerPublishResult.retryableFailure(confirm == null ? "no confirm" : confirm.getReason());
                });
    }

    @Override
    public void publish(String destination, String key, String payload) {
        rabbitTemplate.convertAndSend(IMConstant.MQ_EXCHANGE_NAME, destination, payload);
    }

    @Override
    public void publishDelayed(String destination, String key, String payload, long delayMs) {
        rabbitTemplate.convertAndSend(
                IMConstant.MQ_EXCHANGE_NAME,
                destination,
                payload,
                message -> {
                    message.getMessageProperties().setExpiration(String.valueOf(Math.max(1000L, delayMs)));
                    return message;
                }
        );
    }

    @Override
    public String connectDownlinkDestination(String brokerId) {
        return brokerId;
    }

    @Override
    public String transport() {
        return "rabbitmq";
    }

    private void logUnexpectedConfirm(CorrelationData correlationData, boolean ack, String cause) {
        if (!ack) {
            log.warn("Broker 未确认消息: correlationData={}, cause={}", correlationData, cause);
        }
    }

    private void logReturn(ReturnedMessage returnedMessage) {
        log.warn("消息无法路由到任何队列: exchange={}, routingKey={}, replyText={}",
                returnedMessage.getExchange(), returnedMessage.getRoutingKey(), returnedMessage.getReplyText());
    }
}
