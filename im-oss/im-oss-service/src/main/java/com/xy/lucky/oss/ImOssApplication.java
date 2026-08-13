package com.xy.lucky.oss;

import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableAsync
@EnableScheduling
@EnableDubbo(scanBasePackages = "com.xy.lucky.oss")
@SpringBootApplication
public class ImOssApplication {

    public static void main(String[] args) {
        System.setProperty("aws.java.v1.disableDeprecationAnnouncement", "true");
        System.setProperty("aws.java.v1.printLocation", "false");
        SpringApplication.run(ImOssApplication.class, args);
    }
}
