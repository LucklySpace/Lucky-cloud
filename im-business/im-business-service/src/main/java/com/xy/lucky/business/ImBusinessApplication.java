package com.xy.lucky.business;

import com.xy.lucky.business.config.ServerRuntimeHintsConfig;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@EnableAsync
@EnableDubbo
@EnableTransactionManagement
@SpringBootApplication
@ImportRuntimeHints(ServerRuntimeHintsConfig.class)
public class ImBusinessApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImBusinessApplication.class, args);
    }
}
