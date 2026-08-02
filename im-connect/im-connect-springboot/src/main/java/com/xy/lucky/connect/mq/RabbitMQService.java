package com.xy.lucky.connect.mq;

import com.rabbitmq.client.Channel;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.MessageHandler;
import com.xy.lucky.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * RabbitMQ 服务类
 * <p>
 * 使用 Spring AMQP 处理 RabbitMQ 消息发送和接收。
 * 从 YML 配置中获取服务名称，并结合 brokerId 动态注册队列。
 * 监听动态队列，处理消息并发布事件。
 *
 * @author Lucky
 */
@Slf4j(topic = LogConstant.Rabbit)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class RabbitMQService implements MessageBrokerPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final MessageHandler messageHandler;

    /**
     * 使用机器码作为队列名称，保持与 core 模块一致
     */
    @Value("${brokerId}")
    private String queueName;

    /**
     * 业务交换机名称
     */
    @Value("${lucky.im.connect.rabbitmq.exchange:IM-SERVER}")
    private String exchangeName;

    /**
     * 错误队列名称（同时作为错误 routingKey）
     */
    @Value("${lucky.im.connect.rabbitmq.errorQueue:im.error}")
    private String errorRoutingKey;

    /**
     * 发布确认等待超时（毫秒）。要求 spring.rabbitmq.publisher-confirm-type=correlated。
     * 超时/未确认视为发送失败，由调用方（上行入口）据此回执客户端失败以触发重发。
     */
    @Value("${lucky.im.connect.rabbitmq.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

    @Override
    public void publish(String destination, String key, String message) {
        if (!StringUtils.hasText(destination) || !StringUtils.hasText(message)) {
            log.warn("RabbitMQ 发布跳过: event=mq.publish action=skip transport=rabbitmq routingKey={} reason=empty_destination_or_payload",
                    destination);
            return;
        }
        try {
            rabbitTemplate.convertAndSend(exchangeName, destination, message);
            log.debug("RabbitMQ 发布成功: event=mq.publish action=send transport=rabbitmq exchange={} routingKey={} payloadSize={}",
                    exchangeName, destination, payloadSize(message));
        } catch (Exception e) {
            log.error("RabbitMQ 发布失败: event=mq.publish action=send transport=rabbitmq exchange={} routingKey={} payloadSize={}",
                    exchangeName, destination, payloadSize(message), e);
        }
    }

    /**
     * 发送消息到 Broker，并以“发布确认（publisher confirm）”结果作为成功依据。
     * <p>
     * 关键可靠性语义：只有当 Broker 明确 ack 后，返回的 future 才为 {@code true}。
     * 连接不可用（同步异常）、Broker nack、或确认超时均返回 {@code false}，
     * 调用方据此避免向客户端回执“已接收”，从而不丢消息。
     * <p>
     * future 在 RabbitMQ 确认线程上完成，回调中若需回写 Netty Channel 是线程安全的。
     */
    @Override
    public CompletableFuture<Boolean> publishConfirmed(String destination, String key, String message, String correlationId) {
        String routingKey = destination;
        if (!StringUtils.hasText(routingKey) || !StringUtils.hasText(message)) {
            log.warn("RabbitMQ 发布跳过: event=mq.publish action=skip transport=rabbitmq routingKey={} reason=empty_destination_or_payload",
                    routingKey);
            return CompletableFuture.completedFuture(false);
        }

        String corrId = StringUtils.hasText(correlationId) ? correlationId : UUID.randomUUID().toString();
        CorrelationData correlationData = new CorrelationData(corrId);
        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, message, correlationData);
        } catch (Exception e) {
            // 连接不可用等同步异常：立即判定失败，不进入确认等待
            log.error("RabbitMQ 发布同步异常: event=mq.publish action=send transport=rabbitmq exchange={} routingKey={} corrId={} payloadSize={}",
                    exchangeName, routingKey, corrId, payloadSize(message), e);
            return CompletableFuture.completedFuture(false);
        }

        return correlationData.getFuture()
                .orTimeout(confirmTimeoutMs, TimeUnit.MILLISECONDS)
                .handle((confirm, ex) -> {
                    if (ex != null) {
                        log.warn("RabbitMQ 发布确认异常: event=mq.publish action=confirm transport=rabbitmq routingKey={} corrId={} payloadSize={} reason={}",
                                routingKey, corrId, payloadSize(message), ex.toString());
                        return false;
                    }
                    // mandatory=true 时无匹配队列：Broker 先 return 再 ack，只看 ack 会把丢弃的消息误判为投递成功。
                    // Spring AMQP 保证 returned 在 future 完成前写入 CorrelationData，故此处可安全读取。
                    ReturnedMessage returned = correlationData.getReturned();
                    if (returned != null) {
                        log.error("RabbitMQ 消息不可路由: event=mq.publish action=return transport=rabbitmq exchange={} routingKey={} corrId={} payloadSize={} replyText={}",
                                returned.getExchange(), returned.getRoutingKey(), corrId, payloadSize(message), returned.getReplyText());
                        return false;
                    }
                    boolean ack = confirm != null && confirm.isAck();
                    if (!ack) {
                        log.warn("RabbitMQ Broker 未确认: event=mq.publish action=nack transport=rabbitmq routingKey={} corrId={} payloadSize={} reason={}",
                                routingKey, corrId, payloadSize(message), confirm != null ? confirm.getReason() : "null");
                    }
                    if (ack) {
                        log.debug("RabbitMQ 发布确认成功: event=mq.publish action=ack transport=rabbitmq routingKey={} corrId={} payloadSize={}",
                                routingKey, corrId, payloadSize(message));
                    }
                    return ack;
                });
    }

    @Override
    public String transport() {
        return "rabbitmq";
    }

    /**
     * 发送错误消息到错误队列
     *
     * @param message 错误消息内容
     */
    public void sendErrorMessage(String message) {
        if (!StringUtils.hasText(message)) {
            log.warn("错误队列发送跳过: event=mq.error action=skip transport=rabbitmq reason=empty_payload");
            return;
        }
        publish(errorRoutingKey, null, message);
    }

    /**
     * 监听队列（手动 ack）
     *
     * @param message     接收到的消息内容
     * @param amqpMessage AMQP 消息对象
     * @param channel     底层 Channel，用于 ack/nack
     */
    @RabbitListener(queues = "${brokerId}", containerFactory = "rabbitListenerContainerFactory")
    public void handleMessage(String message, Message amqpMessage, Channel channel) {
        log.debug("收到 RabbitMQ 下行消息: event=mq.consume action=receive transport=rabbitmq queue={} messageId={} payloadSize={}",
                queueName, amqpMessage.getMessageProperties().getMessageId(), payloadSize(message));
        try {
            messageHandler.handleMessage(message);
            Long tag = amqpMessage.getMessageProperties().getDeliveryTag();
            if (tag != null) {
                channel.basicAck(tag, false);
            }
        } catch (Exception e) {
            log.error("RabbitMQ 下行消息处理失败: event=mq.consume action=handle transport=rabbitmq queue={} messageId={} payloadSize={}",
                    queueName, amqpMessage.getMessageProperties().getMessageId(), payloadSize(message), e);
            String errorMsg = String.format("msgId=%s, error=%s, payloadSize=%s",
                    amqpMessage.getMessageProperties().getMessageId(),
                    e.getMessage(),
                    payloadSize(message));
            sendErrorMessage(errorMsg);
            try {
                Long tag = amqpMessage.getMessageProperties().getDeliveryTag();
                if (tag != null) {
                    channel.basicNack(tag, false, false);
                }
            } catch (Exception ex) {
                log.error("RabbitMQ 下行消息 nack 失败: event=mq.consume action=nack transport=rabbitmq queue={} messageId={}",
                        queueName, amqpMessage.getMessageProperties().getMessageId(), ex);
            }
        }
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
