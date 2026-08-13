package com.xy.lucky.mq.rabbit.autoconfigure;

import com.xy.lucky.mq.rabbit.core.RabbitTemplateFactory;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.RabbitProperties;
import org.springframework.boot.amqp.autoconfigure.RabbitTemplateConfigurer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ImRabbitAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ImRabbitAutoConfiguration.class))
            .withUserConfiguration(RabbitInfrastructure.class);

    @Test
    void createsFactoryWhenRabbitInfrastructureExists() {
        contextRunner.run(context -> assertThat(context).hasSingleBean(RabbitTemplateFactory.class));
    }

    @Test
    void keepsUserFactory() {
        contextRunner.withBean(RabbitTemplateFactory.class,
                        () -> mock(RabbitTemplateFactory.class))
                .run(context -> assertThat(context).hasSingleBean(RabbitTemplateFactory.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class RabbitInfrastructure {

        @Bean
        ConnectionFactory connectionFactory() {
            return mock(ConnectionFactory.class);
        }

        @Bean
        RabbitTemplateConfigurer rabbitTemplateConfigurer() {
            return new RabbitTemplateConfigurer(new RabbitProperties());
        }
    }
}
