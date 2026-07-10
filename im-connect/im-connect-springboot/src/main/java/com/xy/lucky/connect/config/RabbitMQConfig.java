package com.xy.lucky.connect.config;

import com.xy.lucky.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 配置类
 * <p>
 * - 连接工厂由 Spring Boot 自动配置（spring.rabbitmq.*）
 * - 本类只负责：消息转换器 / RabbitTemplate / Listener 工厂 / 交换机&队列声明
 *
 * @author Lucky
 */
@Slf4j
@Configuration
public class RabbitMQConfig {

    @Value("${brokerId:}")
    private String brokerId;

    /**
     * 业务交换机名称
     */
    @Value("${lucky.im.connect.rabbitmq.exchange:IM-SERVER}")
    private String exchangeName;

    /**
     * 错误队列名称（同时作为错误 routingKey）
     */
    @Value("${lucky.im.connect.rabbitmq.errorQueue:im.error}")
    private String errorQueueName;

    @Value("${spring.rabbitmq.listener.simple.auto-startup:true}")
    private boolean listenerAutoStartup;

    /**
     * 下行推送消费并发（可按节点承载连接数横向调优）。
     * 默认值较原先(1/5/10)提高，以匹配高并发下行扇出；仍可通过配置下压。
     */
    @Value("${lucky.im.connect.rabbitmq.listener.concurrent-consumers:8}")
    private int concurrentConsumers;

    @Value("${lucky.im.connect.rabbitmq.listener.max-concurrent-consumers:32}")
    private int maxConcurrentConsumers;

    @Value("${lucky.im.connect.rabbitmq.listener.prefetch:64}")
    private int prefetchCount;

    /**
     * 消息转换器：MQ 载荷为发送方手动序列化好的纯 JSON String
     * （im-connect {@code toPlainJSONString} / im-message {@code toJSONString}），
     * 必须用 SimpleMessageConverter 原样透传。
     * <p>
     * 若用 Jackson2JsonMessageConverter，convertAndSend(String) 会把 String 再序列化一层
     * （得到 {@code "{\"code\":...}"}），与 im-message 端（Spring Boot 默认 SimpleMessageConverter）
     * 不一致，导致上行消费方 IMessageWrap 反序列化失败（no String-argument constructor）。
     */
    @Bean
    public MessageConverter messageConverter() {
        return new SimpleMessageConverter();
    }

    /**
     * 配置 RabbitTemplate，并开启 confirm / return 回调
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);

        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.warn("RabbitMQ 消息发送失败: correlationData={}, cause={}", correlationData, cause);
            }
        });

        template.setReturnsCallback(returned -> log.warn(
                "RabbitMQ 消息返回: message={}, replyCode={}, replyText={}, exchange={}, routingKey={}",
                returned.getMessage(), returned.getReplyCode(), returned.getReplyText(),
                returned.getExchange(), returned.getRoutingKey()));

        log.info("RabbitTemplate 配置完成");
        return template;
    }

    /**
     * 配置 RabbitListener 容器工厂（手动 ACK）
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        int concurrent = Math.max(1, concurrentConsumers);
        int max = Math.max(concurrent, maxConcurrentConsumers);
        int prefetch = Math.max(1, prefetchCount);

        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setConcurrentConsumers(concurrent);
        factory.setMaxConcurrentConsumers(max);
        factory.setPrefetchCount(prefetch);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setAutoStartup(listenerAutoStartup);

        log.info("RabbitListener 容器工厂配置完成: autoStartup={}, concurrent={}, max={}, prefetch={}",
                listenerAutoStartup, concurrent, max, prefetch);
        return factory;
    }

    /**
     * 声明业务交换机
     */
    @Bean
    public DirectExchange imServerExchange() {
        DirectExchange exchange = ExchangeBuilder
                .directExchange(exchangeName)
                .durable(true)
                .build();
        log.info("声明交换机: {}", exchangeName);
        return exchange;
    }

    /**
     * 声明业务队列（使用 brokerId 作为队列名）
     */
    @Bean
    public Queue imConnectQueue() {
        if (!StringUtils.hasText(brokerId)) {
            log.warn("brokerId 为空，无法创建队列");
            return null;
        }

        Queue queue = QueueBuilder
                .durable(brokerId)
                .exclusive()
                .autoDelete()
                .build();
        log.info("声明队列: {}", brokerId);
        return queue;
    }

    /**
     * 绑定业务队列到交换机（routingKey = brokerId）
     */
    @Bean
    public Binding imConnectBinding(Queue imConnectQueue,
                                    DirectExchange imServerExchange) {
        if (imConnectQueue == null) {
            return null;
        }
        Binding binding = BindingBuilder
                .bind(imConnectQueue)
                .to(imServerExchange)
                .with(brokerId);
        log.info("绑定队列到交换机: queue={}, exchange={}, routingKey={}",
                brokerId, imServerExchange.getName(), brokerId);
        return binding;
    }

    /**
     * 绑定错误队列到交换机（routingKey = 错误队列名）
     */
    @Bean
    public Binding errorQueueBinding(Queue errorQueue,
                                     DirectExchange imServerExchange) {
        Binding binding = BindingBuilder
                .bind(errorQueue)
                .to(imServerExchange)
                .with(errorQueueName);
        log.info("绑定错误队列到交换机: queue={}, exchange={}, routingKey={}",
                errorQueueName, imServerExchange.getName(), errorQueueName);
        return binding;
    }
}
