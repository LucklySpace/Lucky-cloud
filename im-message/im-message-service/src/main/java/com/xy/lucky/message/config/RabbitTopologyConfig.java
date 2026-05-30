package com.xy.lucky.message.config;

import com.xy.lucky.core.constants.IMConstant;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
@EnableRabbit
public class RabbitTopologyConfig {

    @Value("${lucky.im.message.rabbit.upstream.queue:" + MessageRabbitConstants.UPSTREAM_QUEUE + "}")
    private String upstreamQueueName;

    @Value("${lucky.im.message.rabbit.upstream.routing-key:" + MessageRabbitConstants.UPSTREAM_ROUTING_KEY + "}")
    private String upstreamRoutingKey;

    @Value("${lucky.im.message.rabbit.mute.delay-queue:" + MessageRabbitConstants.MUTE_DELAY_QUEUE + "}")
    private String muteDelayQueueName;

    @Value("${lucky.im.message.rabbit.mute.delay-routing-key:" + MessageRabbitConstants.MUTE_DELAY_ROUTING_KEY + "}")
    private String muteDelayRoutingKey;

    @Value("${lucky.im.message.rabbit.mute.release-queue:" + MessageRabbitConstants.MUTE_RELEASE_QUEUE + "}")
    private String muteReleaseQueueName;

    @Value("${lucky.im.message.rabbit.mute.release-routing-key:" + MessageRabbitConstants.MUTE_RELEASE_ROUTING_KEY + "}")
    private String muteReleaseRoutingKey;

    @Bean("imServerExchange")
    public DirectExchange imServerExchange() {
        return new DirectExchange(IMConstant.MQ_EXCHANGE_NAME, true, false);
    }

    @Bean("upstreamQueue")
    public Queue upstreamQueue() {
        return QueueBuilder.durable(upstreamQueueName).build();
    }

    @Bean
    public Binding upstreamBinding(
            @Qualifier("upstreamQueue") Queue upstreamQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(upstreamQueue).to(imServerExchange).with(upstreamRoutingKey);
    }

    @Bean("muteReleaseQueue")
    public Queue muteReleaseQueue() {
        return QueueBuilder.durable(muteReleaseQueueName).build();
    }

    @Bean("muteDelayQueue")
    public Queue muteDelayQueue() {
        Map<String, Object> args = new HashMap<>(2);
        args.put("x-dead-letter-exchange", IMConstant.MQ_EXCHANGE_NAME);
        args.put("x-dead-letter-routing-key", muteReleaseRoutingKey);
        return QueueBuilder.durable(muteDelayQueueName).withArguments(args).build();
    }

    @Bean
    public Binding muteDelayBinding(
            @Qualifier("muteDelayQueue") Queue muteDelayQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(muteDelayQueue).to(imServerExchange).with(muteDelayRoutingKey);
    }

    @Bean
    public Binding muteReleaseBinding(
            @Qualifier("muteReleaseQueue") Queue muteReleaseQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(muteReleaseQueue).to(imServerExchange).with(muteReleaseRoutingKey);
    }
}
