package com.xy.lucky.connect.config;

import com.xy.lucky.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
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

    /**
     * 业务队列空闲过期时间（ms）。队列在无消费者且无活动持续该时长后由 Broker 自动删除，
     * 用于清理下线/缩容节点残留的孤儿队列；须显著大于一次重连窗口，避免抖动期间误删。默认 10min。
     */
    @Value("${lucky.im.connect.rabbitmq.queueExpiresMs:300000}")
    private long queueExpiresMs;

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
     * 若用 Jackson JSON MessageConverter，convertAndSend(String) 会把 String 再序列化一层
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
                log.warn("RabbitMQ 发布未确认: event=mq.publish action=confirm transport=rabbitmq status=failed corrId={} reason={}",
                        correlationData != null ? correlationData.getId() : null, cause);
            }
        });

        template.setReturnsCallback(returned -> log.warn(
                "RabbitMQ 消息不可路由: event=mq.publish action=return transport=rabbitmq status=failed replyCode={} replyText={} exchange={} routingKey={} payloadSize={}",
                returned.getReplyCode(), returned.getReplyText(),
                returned.getExchange(), returned.getRoutingKey(),
                returned.getMessage() != null && returned.getMessage().getBody() != null
                        ? returned.getMessage().getBody().length : 0));

        log.info("RabbitTemplate 配置完成: event=mq.template action=init transport=rabbitmq status=ready mandatory=true");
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

        log.info("RabbitListener 容器工厂配置完成: event=mq.listener action=init transport=rabbitmq status=ready autoStartup={} concurrent={} max={} prefetch={}",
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
        log.info("声明交换机: event=mq.topology action=declare-exchange transport=rabbitmq status=ready exchange={}",
                exchangeName);
        return exchange;
    }

    /**
     * 声明业务队列（使用 brokerId 作为队列名）
     */
    @Bean
    public Queue imConnectQueue() {
        if (!StringUtils.hasText(brokerId)) {
            log.warn("声明队列跳过: event=mq.topology action=declare-queue transport=rabbitmq status=skipped reason=empty_broker_id");
            return null;
        }

        // 关键修复：不再用 exclusive()/autoDelete()。
        // 二者会让队列随「声明连接断开」或「最后一个消费者离开」被删除——连接抖动/消费者重启的瞬间
        // 队列+绑定即消失，而 Redis 中该用户 brokerId 仍在(在线)，im-message 照发 → 在线用户 NO_ROUTE。
        // 改为持久命名队列：绑定常驻，抖动期间消息缓冲在队列、消费者重连后继续消费，不再 NO_ROUTE。
        // x-expires 仅在「真正长时间无消费者且无活动」时清理孤儿队列（缩容/下线节点），不影响短暂抖动。
        Queue queue = QueueBuilder
                .durable(brokerId)
                .withArgument("x-expires", queueExpiresMs)
                .build();
        log.info("声明队列: event=mq.topology action=declare-queue transport=rabbitmq status=ready queue={} expiresMs={}",
                brokerId, queueExpiresMs);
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
        log.info("绑定队列到交换机: event=mq.topology action=bind transport=rabbitmq status=ready queue={} exchange={} routingKey={}",
                brokerId, imServerExchange.getName(), brokerId);
        return binding;
    }

    /**
     * 声明错误队列（持久命名队列）。
     * <p>此前只有 {@link #errorQueueBinding} 绑定、<b>无队列声明</b>——由于当时只有 {@code imConnectQueue}
     * 一个 Queue bean，绑定按类型误注入了它，且 {@code im.error} 从未被声明；{@code ErrorQueueListener}
     * 消费时对 {@code im.error} 做被动声明 → {@code NOT_FOUND(404)} → 监听容器启动失败、应用起不来。
     * <p>持久命名队列由 RabbitAdmin 在启动时主动声明，消费者启动前即存在；显式此 bean 后，
     * {@code errorQueueBinding} 也会按参数名注入到本队列（而非 imConnectQueue）。
     */
    @Bean
    public Queue errorQueue() {
        Queue queue = QueueBuilder.durable(errorQueueName).build();
        log.info("声明错误队列: event=mq.topology action=declare-error-queue transport=rabbitmq status=ready queue={}",
                errorQueueName);
        return queue;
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
        log.info("绑定错误队列到交换机: event=mq.topology action=bind-error transport=rabbitmq status=ready queue={} exchange={} routingKey={}",
                errorQueueName, imServerExchange.getName(), errorQueueName);
        return binding;
    }
}
