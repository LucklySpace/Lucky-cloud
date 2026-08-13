package com.xy.lucky.ai;

import com.xy.lucky.ai.tools.weather.WeatherHttpService;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.web.service.registry.ImportHttpServices;

@SpringBootApplication
@EnableCaching
@ImportHttpServices(group = "weather", types = WeatherHttpService.class)
@OpenAPIDefinition(
        info = @Info(
                title = "IM AI API",
                version = "v1",
                description = "智能对话与知识库接口"
        )
)
public class ImAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImAiApplication.class, args);
    }

}
