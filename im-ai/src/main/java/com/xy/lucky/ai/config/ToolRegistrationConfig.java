package com.xy.lucky.ai.config;

import com.xy.lucky.ai.tools.time.DateTimeTool;
import com.xy.lucky.ai.tools.weather.WeatherHttpService;
import com.xy.lucky.ai.tools.weather.WeatherTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ToolRegistrationConfig {

    /**
     * Spring 会自动注入容器中所有 Tool 实现类
     */
    @Bean
    public ToolCallbackProvider toolCallbackProvider(WeatherHttpService weatherHttpService) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(new DateTimeTool(), new WeatherTool(weatherHttpService))
                .build();
    }
}
