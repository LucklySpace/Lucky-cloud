package com.xy.lucky.mq.rabbit.autoconfigure;

import com.xy.lucky.mq.rabbit.core.RabbitTemplateFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.amqp.autoconfigure.RabbitTemplateConfigurer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/** RabbitMQ 可靠发布扩展；队列、交换机和路由键仍由业务模块声明。 */
@AutoConfiguration(after = RabbitAutoConfiguration.class)
@ConditionalOnClass({RabbitTemplate.class, RabbitTemplateConfigurer.class})
@ConditionalOnBean({ConnectionFactory.class, RabbitTemplateConfigurer.class})
public class ImRabbitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    RabbitTemplateFactory rabbitTemplateFactory(
            ConnectionFactory connectionFactory,
            RabbitTemplateConfigurer configurer) {
        return new RabbitTemplateFactory(connectionFactory, configurer);
    }
}
