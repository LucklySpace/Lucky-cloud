package com.xy.lucky.live.mq;

import com.xy.lucky.core.constants.IMConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class RabbitLiveBrokerPublisher implements LiveBrokerPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Value("${lucky.im.live.rabbitmq.exchange:" + IMConstant.MQ_EXCHANGE_NAME + "}")
    private String exchangeName;

    @Override
    public void publishDownlink(String brokerId, String payload) {
        rabbitTemplate.convertAndSend(exchangeName, brokerId, payload);
    }

    @Override
    public String transport() {
        return "rabbitmq";
    }
}
