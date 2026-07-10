package com.xy.lucky.message;

import com.xy.lucky.message.config.ServerRuntimeHintsConfig;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.scheduling.annotation.EnableAsync;

// 说明：本服务不直连数据库（数据操作全部通过 Dubbo 远程调用 im-database），
// 因此排除 DataSourceAutoConfiguration，也不启用本地事务管理。
// 服务方法不得使用 @Transactional —— 既无 TransactionManager，本地事务也无法覆盖远程 Dubbo 调用。
@EnableAsync
@EnableDubbo(scanBasePackages = "com.xy.lucky.message")
@ComponentScan(basePackages = {
        "com.xy.lucky.message",
        "com.xy.lucky.general",
        "com.xy.lucky.mq"
})
@SpringBootApplication(exclude = {ManagementWebSecurityAutoConfiguration.class, DataSourceAutoConfiguration.class, SecurityAutoConfiguration.class})
@ImportRuntimeHints(ServerRuntimeHintsConfig.class)
public class ImMessageApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImMessageApplication.class, args);
    }
}
