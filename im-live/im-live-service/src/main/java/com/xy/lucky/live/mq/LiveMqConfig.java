package com.xy.lucky.live.mq;

import com.xy.lucky.core.constants.IMConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * im-live 的 RabbitMQ 拓扑与基础组件。
 *
 * <p>连接工厂由 Spring Boot 自动配置（spring.rabbitmq.*）。本类只声明 im-live 作为「信令直连 connect」
 * 所需的最小拓扑：一个上行呼叫信令队列（消费 connect 直投的 {@code VIDEO_MESSAGE}），
 * 复用 connect 声明的 {@code IM-SERVER} 交换机；下行沿用 connect 的 per-broker 队列，无需在此声明。</p>
 *
 * <p>消息转换器与 connect / im-message 一致用 {@link SimpleMessageConverter}：MQ 载荷是发送方手动
 * 序列化好的纯 JSON String，必须原样透传，否则两侧 {@code IMessageWrap} 反序列化不一致。</p>
 */
@Slf4j
@Configuration
@EnableRabbit
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class LiveMqConfig {

    @Value("${lucky.im.live.rabbitmq.exchange:" + IMConstant.MQ_EXCHANGE_NAME + "}")
    private String exchangeName;

    @Value("${lucky.im.live.rabbitmq.upstream.queue:" + LiveRabbitConstants.UPSTREAM_QUEUE + "}")
    private String upstreamQueueName;

    @Value("${lucky.im.live.rabbitmq.upstream.routing-key:" + LiveRabbitConstants.UPSTREAM_ROUTING_KEY + "}")
    private String upstreamRoutingKey;

    @Value("${lucky.im.live.rabbitmq.listener.concurrent-consumers:4}")
    private int concurrentConsumers;

    @Value("${lucky.im.live.rabbitmq.listener.max-concurrent-consumers:16}")
    private int maxConcurrentConsumers;

    @Value("${lucky.im.live.rabbitmq.listener.prefetch:32}")
    private int prefetchCount;

    /**
     * 纯 JSON String 透传，与 connect 的生产端一致（{@code toPlainJSONString}）。
     */
    @Bean
    public MessageConverter messageConverter() {
        return new SimpleMessageConverter();
    }

    /**
     * 下行发布用的 RabbitTemplate：mandatory=true，无匹配队列时回退告警（不阻断状态机）。
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);
        template.setReturnsCallback(returned -> log.warn(
                "通话下行无法路由: event=call.downlink action=return transport=rabbitmq status=dropped exchange={} routingKey={} replyText={}",
                returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));
        return template;
    }

    /**
     * 上行监听容器工厂（手动 ACK），供 {@link CallSignalUpstreamListener} 使用。
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        int concurrent = Math.max(1, concurrentConsumers);
        int max = Math.max(concurrent, maxConcurrentConsumers);
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setConcurrentConsumers(concurrent);
        factory.setMaxConcurrentConsumers(max);
        factory.setPrefetchCount(Math.max(1, prefetchCount));
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        log.info("im-live RabbitListener 容器工厂就绪: event=mq.listener action=init transport=rabbitmq status=ready concurrent={} max={} prefetch={}",
                concurrent, max, prefetchCount);
        return factory;
    }

    /** 复用 connect 声明的业务交换机（幂等声明；名称一致即同一交换机）。 */
    @Bean
    public DirectExchange imServerExchange() {
        return new DirectExchange(exchangeName, true, false);
    }

    /** 上行呼叫信令队列（持久命名，本服务独占消费）。 */
    @Bean
    public Queue liveUpstreamQueue() {
        return QueueBuilder.durable(upstreamQueueName).build();
    }

    @Bean
    public Binding liveUpstreamBinding(@Qualifier("liveUpstreamQueue") Queue liveUpstreamQueue,
                                       @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        Binding binding = BindingBuilder.bind(liveUpstreamQueue).to(imServerExchange).with(upstreamRoutingKey);
        log.info("绑定 im-live 上行队列: event=mq.topology action=bind transport=rabbitmq status=ready queue={} exchange={} routingKey={}",
                upstreamQueueName, exchangeName, upstreamRoutingKey);
        return binding;
    }
}
