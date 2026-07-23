package com.xy.lucky.message.listener;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 上行入口。业务处理统一委托给 {@link ClientUpstreamMessageListener}。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class RabbitClientUpstreamMessageListener {

    private final ClientUpstreamMessageListener delegate;

    @RabbitListener(queues = "#{upstreamQueueNames}")
    public void onUpstreamMessage(String body) {
        delegate.onUpstreamMessage(body);
    }
}
