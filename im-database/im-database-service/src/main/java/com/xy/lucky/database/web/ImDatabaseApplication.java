package com.xy.lucky.database.web;

import com.github.xiaoymin.knife4j.spring.annotations.EnableKnife4j;
import com.xy.lucky.database.web.shard.ShardTableAutoCreator;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@EnableKnife4j
@EnableAsync
@EnableScheduling
@EnableDubbo(scanBasePackages = "com.xy.lucky.database.web")
@EnableTransactionManagement
@SpringBootApplication(exclude = {
        SecurityAutoConfiguration.class
})
public class ImDatabaseApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(ImDatabaseApplication.class);
        //app.addListeners(new ShardTableAutoCreator());
        app.run(args);
    }

}
