package com.xy.lucky.push.config;

import com.xy.lucky.core.constants.IMConstant;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
@EnableRabbit
public class PushRabbitTopologyConfig {

    @Value("${lucky.im.push.rabbit.offline-queue:" + PushRabbitConstants.OFFLINE_QUEUE + "}")
    private String offlineQueue;

    @Value("${lucky.im.push.rabbit.offline-routing-key:" + PushRabbitConstants.OFFLINE_ROUTING_KEY + "}")
    private String offlineRoutingKey;

    @Value("${lucky.im.push.rabbit.offline-dlq:" + PushRabbitConstants.OFFLINE_DLQ + "}")
    private String offlineDlq;

    @Value("${lucky.im.push.rabbit.offline-dlq-routing-key:" + PushRabbitConstants.OFFLINE_DLQ_ROUTING_KEY + "}")
    private String offlineDlqRoutingKey;

    @Bean("pushImServerExchange")
    public DirectExchange pushImServerExchange() {
        return new DirectExchange(IMConstant.MQ_EXCHANGE_NAME, true, false);
    }

    @Bean("pushOfflineQueue")
    public Queue pushOfflineQueue() {
        Map<String, Object> args = new HashMap<>(2);
        args.put("x-dead-letter-exchange", IMConstant.MQ_EXCHANGE_NAME);
        args.put("x-dead-letter-routing-key", offlineDlqRoutingKey);
        return QueueBuilder.durable(offlineQueue).withArguments(args).build();
    }

    @Bean
    public Binding pushOfflineBinding(
            @Qualifier("pushOfflineQueue") Queue pushOfflineQueue,
            @Qualifier("pushImServerExchange") DirectExchange pushImServerExchange) {
        return BindingBuilder.bind(pushOfflineQueue).to(pushImServerExchange).with(offlineRoutingKey);
    }

    @Bean("pushOfflineDlq")
    public Queue pushOfflineDlq() {
        return QueueBuilder.durable(offlineDlq).build();
    }

    @Bean
    public Binding pushOfflineDlqBinding(
            @Qualifier("pushOfflineDlq") Queue pushOfflineDlq,
            @Qualifier("pushImServerExchange") DirectExchange pushImServerExchange) {
        return BindingBuilder.bind(pushOfflineDlq).to(pushImServerExchange).with(offlineDlqRoutingKey);
    }
}
