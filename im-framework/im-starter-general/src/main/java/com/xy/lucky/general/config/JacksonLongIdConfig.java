package com.xy.lucky.general.config;

import com.xy.lucky.utils.json.LuckyJacksonLongIdModule;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonLongIdConfig {

    @Bean
    public JsonMapperBuilderCustomizer luckyLongIdJacksonCustomizer() {
        return builder -> builder.addModule(LuckyJacksonLongIdModule.create());
    }
}
