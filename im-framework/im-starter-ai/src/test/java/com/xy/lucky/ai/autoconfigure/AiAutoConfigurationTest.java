package com.xy.lucky.ai.autoconfigure;

import com.xy.lucky.ai.LuckyAiClient;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.Mockito.mock;

class AiAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AiAutoConfiguration.class));

    @Test
    void backsOffWithoutProviderManagedBuilder() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(LuckyAiClient.class));
    }

    @Test
    void createsFacadeFromManagedBuilderAndHonorsDisableSwitch() {
        contextRunner.withUserConfiguration(BuilderConfiguration.class)
                .run(context -> assertThat(context).hasSingleBean(LuckyAiClient.class));
        contextRunner.withUserConfiguration(BuilderConfiguration.class)
                .withPropertyValues("lucky.im.ai.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(LuckyAiClient.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class BuilderConfiguration {
        @Bean
        ChatClient.Builder chatClientBuilder() {
            ChatClient.Builder builder = mock(ChatClient.Builder.class, RETURNS_SELF);
            org.mockito.Mockito.when(builder.build()).thenReturn(mock(ChatClient.class));
            return builder;
        }
    }
}
