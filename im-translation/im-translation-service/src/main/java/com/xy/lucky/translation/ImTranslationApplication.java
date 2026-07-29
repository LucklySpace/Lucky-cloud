package com.xy.lucky.translation;

import com.xy.lucky.translation.config.TranslationProperties;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@EnableDubbo(scanBasePackages = "com.xy.lucky.translation.rpc")
@MapperScan("com.xy.lucky.translation.mapper")
@EnableConfigurationProperties(TranslationProperties.class)
@SpringBootApplication(exclude = {SecurityAutoConfiguration.class})
@OpenAPIDefinition(info = @Info(title = "IM Translation API", version = "v1", description = "IM 消息翻译服务"))
public class ImTranslationApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImTranslationApplication.class, args);
    }
}
