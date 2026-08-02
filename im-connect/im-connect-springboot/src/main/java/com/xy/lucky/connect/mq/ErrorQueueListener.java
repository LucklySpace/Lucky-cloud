package com.xy.lucky.connect.mq;

import com.rabbitmq.client.Channel;
import com.xy.lucky.connect.config.LogConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 错误队列消费者。
 * <p>
 * 下行消息处理失败时 {@link RabbitMQService} 会 {@code basicNack(requeue=false)} 并把出错载荷发到
 * {@code im.error} 队列。此前该队列<b>无消费者</b>——只增不减、故障不可见、且无界增长。
 * <p>
 * 本消费者把它排空并以 ERROR 级别结构化告警（带累计计数，供监控/告警规则命中），随后 ack 丢弃以止血。
 * 用户消息不会因此丢失：可靠性由 im-message 的 outbox 重投 + 离线补投 + 客户端按 sequence 游标补齐兜底，
 * 本队列仅承载「已不可重试的毒消息 / 处理异常载荷」，用于观测而非补偿。
 * <p>
 * 注：队列限长/TTL 需删重建队列（改 declare 参数会 PRECONDITION_FAILED），属 ops 侧可选加固，这里不硬编。
 */
@Slf4j(topic = LogConstant.Rabbit)
@Component
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class ErrorQueueListener {

    private final AtomicLong errorCount = new AtomicLong();

    @RabbitListener(queues = "${lucky.im.connect.rabbitmq.errorQueue:im.error}",
            containerFactory = "rabbitListenerContainerFactory")
    public void handleError(String message, Message amqpMessage, Channel channel) {
        long total = errorCount.incrementAndGet();
        log.error("下行处理失败进入错误队列: event=mq.error action=consume transport=rabbitmq status=received total={} messageId={} payloadSize={}",
                total, amqpMessage.getMessageProperties().getMessageId(), payloadSize(message));
        try {
            Long tag = amqpMessage.getMessageProperties().getDeliveryTag();
            if (tag != null) {
                // ack 丢弃以止血：不再 requeue，避免无界堆积；forensics 已由上面的 ERROR 日志承载
                channel.basicAck(tag, false);
            }
        } catch (Exception e) {
            log.warn("错误队列消息 ack 失败: event=mq.error action=ack transport=rabbitmq status=failed messageId={} reason={}",
                    amqpMessage.getMessageProperties().getMessageId(), e.getMessage(), e);
        }
    }

    /** 供监控/自检读取累计错误数。 */
    public long getErrorCount() {
        return errorCount.get();
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
