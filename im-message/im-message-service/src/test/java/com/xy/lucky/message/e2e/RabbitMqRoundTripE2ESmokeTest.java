package com.xy.lucky.message.e2e;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.GetResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 冒烟 e2e：经<b>真实 RabbitMQ</b> 完成一次 publish → bind → consume 往返。
 *
 * <p>下行投递（im-message → connect）与上行都跑在 RabbitMQ 上，是「新环境最易炸」的另一条基础设施。
 * 本用例用独立、自动删除的 exchange/queue 做端到端往返，验证 MQ 连通 + Spring AMQP 序列化/路由链路，
 * 不污染业务队列。门控同 {@link OfflineMessageRedisE2ESmokeTest}：仅 {@code RUN_E2E=true} 时运行；
 * 地址取自环境变量（CI 起 rabbitmq 服务容器后注入），本地/PR 默认自跳过。
 */
@EnabledIfEnvironmentVariable(named = "RUN_E2E", matches = "true")
class RabbitMqRoundTripE2ESmokeTest {

    @Test
    void publishThenConsumeThroughRealRabbitMq() {
        CachingConnectionFactory connectionFactory = new CachingConnectionFactory(
                env("RABBITMQ_HOST", "127.0.0.1"), Integer.parseInt(env("RABBITMQ_PORT", "5672")));
        connectionFactory.setUsername(env("RABBITMQ_USER", "guest"));
        connectionFactory.setPassword(env("RABBITMQ_PASSWORD", "guest"));

        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        String suffix = UUID.randomUUID().toString();
        String exchange = "IM-E2E-EXCHANGE-" + suffix;
        String queue = "im.e2e.roundtrip." + suffix;
        String routingKey = "e2e-rk";
        try {
            admin.declareExchange(new DirectExchange(exchange, false, true));      // 非持久、自动删除
            admin.declareQueue(new Queue(queue, false, false, true));             // 非持久、独占否、自动删除
            admin.declareBinding(new Binding(queue, Binding.DestinationType.QUEUE, exchange, routingKey, null));

            RabbitTemplate template = new RabbitTemplate(connectionFactory);
            template.setReceiveTimeout(5000L);

            String payload = "e2e-payload-" + suffix;
            template.convertAndSend(exchange, routingKey, payload);

            Object received = template.receiveAndConvert(queue, 5000L);
            assertThat(received).isEqualTo(payload); // 往返一致 → MQ 连通 + 路由 + 序列化 OK
        } finally {
            try {
                admin.deleteQueue(queue);
                admin.deleteExchange(exchange);
            } finally {
                connectionFactory.destroy();
            }
        }
    }

    /**
     * 真实 Broker 可靠性契约：发布者必须收到 confirm；消费者处理失败 nack+requeue 后，
     * 同一持久消息必须再次可见（at-least-once，不允许静默丢失）。
     */
    @Test
    void publisherConfirmAndConsumerNackMustRedeliverSameMessage() throws Exception {
        CachingConnectionFactory connectionFactory = new CachingConnectionFactory(
                env("RABBITMQ_HOST", "127.0.0.1"), Integer.parseInt(env("RABBITMQ_PORT", "5672")));
        connectionFactory.setUsername(env("RABBITMQ_USER", "guest"));
        connectionFactory.setPassword(env("RABBITMQ_PASSWORD", "guest"));
        connectionFactory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);

        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        String suffix = UUID.randomUUID().toString();
        String exchange = "IM-E2E-RELIABLE-EXCHANGE-" + suffix;
        String queue = "im.e2e.reliable." + suffix;
        String routingKey = "reliable-rk";
        org.springframework.amqp.rabbit.connection.Connection connection = null;
        Channel channel = null;
        try {
            admin.declareExchange(new DirectExchange(exchange, true, false));
            admin.declareQueue(new Queue(queue, true, false, false));
            admin.declareBinding(new Binding(queue, Binding.DestinationType.QUEUE, exchange, routingKey, null));

            RabbitTemplate template = new RabbitTemplate(connectionFactory);
            template.setMandatory(true);
            String payload = "reliable-payload-" + suffix;
            CorrelationData correlation = new CorrelationData("confirm-" + suffix);
            template.convertAndSend(exchange, routingKey, payload, message -> {
                message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                return message;
            }, correlation);

            CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            assertThat(confirm.isAck()).isTrue();

            connection = connectionFactory.createConnection();
            channel = connection.createChannel(false);
            GetResponse first = channel.basicGet(queue, false);
            assertThat(first).isNotNull();
            assertThat(new String(first.getBody(), StandardCharsets.UTF_8)).isEqualTo(payload);
            channel.basicNack(first.getEnvelope().getDeliveryTag(), false, true);

            GetResponse redelivered = channel.basicGet(queue, false);
            assertThat(redelivered).isNotNull();
            assertThat(redelivered.getEnvelope().isRedeliver()).isTrue();
            assertThat(new String(redelivered.getBody(), StandardCharsets.UTF_8)).isEqualTo(payload);
            channel.basicAck(redelivered.getEnvelope().getDeliveryTag(), false);
        } finally {
            if (channel != null && channel.isOpen()) {
                channel.close();
            }
            if (connection != null && connection.isOpen()) {
                connection.close();
            }
            try {
                admin.deleteQueue(queue);
                admin.deleteExchange(exchange);
            } finally {
                connectionFactory.destroy();
            }
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return StringUtils.hasText(value) ? value : fallback;
    }
}
