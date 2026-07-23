package com.xy.lucky.live.mq;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class RabbitCallSignalUpstreamListener {

    private final CallSignalUpstreamListener delegate;

    @RabbitListener(
            queues = "${lucky.im.live.rabbitmq.upstream.queue:" + LiveRabbitConstants.UPSTREAM_QUEUE + "}",
            containerFactory = "rabbitListenerContainerFactory")
    public void onUpstream(String body, Message amqpMessage, Channel channel) {
        try {
            delegate.handle(body);
        } catch (Exception e) {
            log.error("处理上行呼叫信令失败(丢弃): body={}, err={}", body, e.getMessage(), e);
        } finally {
            ack(amqpMessage, channel);
        }
    }

    private void ack(Message amqpMessage, Channel channel) {
        try {
            Long tag = amqpMessage.getMessageProperties().getDeliveryTag();
            if (tag != null) {
                channel.basicAck(tag, false);
            }
        } catch (Exception e) {
            log.warn("上行呼叫信令 ack 失败: err={}", e.getMessage());
        }
    }
}
