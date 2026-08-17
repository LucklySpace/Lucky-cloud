package com.xy.lucky.risk;

import com.xy.lucky.risk.config.RiskProperties;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@EnableDubbo(scanBasePackages = "com.xy.lucky.risk.rpc")
@EnableConfigurationProperties(RiskProperties.class)
@SpringBootApplication
public class ImRiskApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImRiskApplication.class, args);
    }
}
