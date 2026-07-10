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
public class RabbitMQService {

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

    /**
     * 发送消息到 Broker（尽力而为，不等待发布确认）。
     * <p>仅用于错误队列等允许丢失的旁路场景；上行业务消息请使用
     * {@link #sendToBrokerConfirmed(String, String, String)} 以保证“消息不丢”。
     *
     * @param routingKey 路由键
     * @param message    消息内容
     */
    public void sendToBroker(String routingKey, String message) {
        if (!StringUtils.hasText(routingKey) || !StringUtils.hasText(message)) {
            log.warn("路由键或消息内容为空，跳过发送: routingKey={}", routingKey);
            return;
        }
        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, message);
            log.debug("消息发送成功: routingKey={}, message={}", routingKey, message);
        } catch (Exception e) {
            log.error("消息发送失败: routingKey={}, message={}", routingKey, message, e);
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
     *
     * @param routingKey    路由键
     * @param message       已序列化的消息载荷
     * @param correlationId 关联 ID（建议使用业务 requestId，便于排查）
     * @return 是否被 Broker 确认接收
     */
    public CompletableFuture<Boolean> sendToBrokerConfirmed(String routingKey, String message, String correlationId) {
        if (!StringUtils.hasText(routingKey) || !StringUtils.hasText(message)) {
            log.warn("路由键或消息内容为空，跳过发送: routingKey={}", routingKey);
            return CompletableFuture.completedFuture(false);
        }

        String corrId = StringUtils.hasText(correlationId) ? correlationId : UUID.randomUUID().toString();
        CorrelationData correlationData = new CorrelationData(corrId);
        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, message, correlationData);
        } catch (Exception e) {
            // 连接不可用等同步异常：立即判定失败，不进入确认等待
            log.error("消息发送失败(同步异常): routingKey={}, corrId={}", routingKey, corrId, e);
            return CompletableFuture.completedFuture(false);
        }

        return correlationData.getFuture()
                .orTimeout(confirmTimeoutMs, TimeUnit.MILLISECONDS)
                .handle((confirm, ex) -> {
                    if (ex != null) {
                        log.warn("发布确认超时/异常: routingKey={}, corrId={}, err={}", routingKey, corrId, ex.toString());
                        return false;
                    }
                    // mandatory=true 时无匹配队列：Broker 先 return 再 ack，只看 ack 会把丢弃的消息误判为投递成功。
                    // Spring AMQP 保证 returned 在 future 完成前写入 CorrelationData，故此处可安全读取。
                    ReturnedMessage returned = correlationData.getReturned();
                    if (returned != null) {
                        log.error("消息无法路由到任何队列(已被丢弃): exchange={}, routingKey={}, corrId={}, replyText={}",
                                returned.getExchange(), returned.getRoutingKey(), corrId, returned.getReplyText());
                        return false;
                    }
                    boolean ack = confirm != null && confirm.isAck();
                    if (!ack) {
                        log.warn("Broker 未确认(nack)消息: routingKey={}, corrId={}, reason={}",
                                routingKey, corrId, confirm != null ? confirm.getReason() : "null");
                    }
                    return ack;
                });
    }

    /**
     * 发送错误消息到错误队列
     *
     * @param message 错误消息内容
     */
    public void sendErrorMessage(String message) {
        if (!StringUtils.hasText(message)) {
            log.warn("错误消息内容为空，跳过发送");
            return;
        }
        sendToBroker(errorRoutingKey, message);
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
        log.debug("收到 RabbitMQ 消息: queue={}, message={}", queueName, message);
        try {
            messageHandler.handleMessage(message);
            Long tag = amqpMessage.getMessageProperties().getDeliveryTag();
            if (tag != null) {
                channel.basicAck(tag, false);
            }
        } catch (Exception e) {
            log.error("处理消息失败: queue={}, message={}", queueName, message, e);
            String errorMsg = String.format("msgId=%s, error=%s, payload=%s",
                    amqpMessage.getMessageProperties().getMessageId(),
                    e.getMessage(),
                    message);
            sendErrorMessage(errorMsg);
            try {
                Long tag = amqpMessage.getMessageProperties().getDeliveryTag();
                if (tag != null) {
                    channel.basicNack(tag, false, false);
                }
            } catch (Exception ex) {
                log.error("消息 nack 失败", ex);
            }
        }
    }

    public String getQueueName() {
        return queueName;
    }
}
