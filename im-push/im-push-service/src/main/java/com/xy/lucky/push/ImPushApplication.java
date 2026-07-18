package com.xy.lucky.push;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableAsync
@EnableScheduling
@EnableDubbo(scanBasePackages = "com.xy.lucky.push.rpc")
@MapperScan("com.xy.lucky.push.mapper")
@SpringBootApplication(exclude = {SecurityAutoConfiguration.class})
@OpenAPIDefinition(info = @Info(title = "IM Push API", version = "v1", description = "IM 离线推送服务"))
public class ImPushApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImPushApplication.class, args);
    }
}
