package com.xy.lucky.database.web;

import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@EnableAsync
@EnableScheduling
@EnableDubbo(scanBasePackages = "com.xy.lucky.database.web")
@EnableTransactionManagement
@SpringBootApplication
public class ImDatabaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImDatabaseApplication.class, args);
    }

}
