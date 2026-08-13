package com.xy.lucky.mq.rabbit.core;

import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate.ConfirmCallback;
import org.springframework.amqp.rabbit.core.RabbitTemplate.ReturnsCallback;
import org.springframework.boot.amqp.autoconfigure.RabbitTemplateConfigurer;

/**
 * 创建带独立 confirm/return 回调的 {@link RabbitTemplate}。
 *
 * <p>基础连接、序列化、重试和超时仍由 Spring Boot 的 {@link RabbitTemplateConfigurer}
 * 统一配置，工厂只叠加每个发布者自己的可靠投递回调。</p>
 */
public class RabbitTemplateFactory {

    private final ConnectionFactory connectionFactory;
    private final RabbitTemplateConfigurer configurer;

    public RabbitTemplateFactory(ConnectionFactory connectionFactory, RabbitTemplateConfigurer configurer) {
        this.connectionFactory = connectionFactory;
        this.configurer = configurer;
    }

    public RabbitTemplate createRabbitTemplate(ConfirmCallback confirmCallback, ReturnsCallback returnsCallback) {
        RabbitTemplate rabbitTemplate = new RabbitTemplate(connectionFactory);
        configurer.configure(rabbitTemplate, connectionFactory);

        // 无法路由的消息必须返回发布者，不能静默丢弃。
        rabbitTemplate.setMandatory(true);
        rabbitTemplate.setConfirmCallback(confirmCallback);
        rabbitTemplate.setReturnsCallback(returnsCallback);
        return rabbitTemplate;
    }
}
