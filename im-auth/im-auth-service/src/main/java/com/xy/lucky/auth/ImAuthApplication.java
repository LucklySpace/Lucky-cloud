package com.xy.lucky.auth;

import com.xy.lucky.auth.security.config.OAuth2Properties;
import com.xy.lucky.auth.security.config.RSAKeyProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;


/**
 * im-auth 认证服务启动入口
 *
 * <p>职责：JWT 令牌签发与校验、多种认证方式（账号密码、短信验证码、二维码扫码）、
 * OAuth2.1 授权码流程、RSA 密钥轮换，以及 im-connect WebSocket 节点信息分发。
 *
 * <p>配置说明：
 * <ul>
 *   <li>认证服务不引入 JDBC 自动配置 — 数据访问统一通过 Dubbo RPC 进入数据层</li>
 *   <li>公共能力均通过 Spring Boot 自动配置加载，不扩大应用组件扫描边界</li>
 *   <li>{@code RSAKeyProperties} 和 {@code OAuth2Properties} 通过 {@code @EnableConfigurationProperties} 显式注册</li>
 * </ul>
 */
@EnableAsync
@EnableScheduling
@EnableAspectJAutoProxy(exposeProxy = true)
@EnableConfigurationProperties({RSAKeyProperties.class, OAuth2Properties.class})
@SpringBootApplication
public class ImAuthApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImAuthApplication.class, args);
    }
}
