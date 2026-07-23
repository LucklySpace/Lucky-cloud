package com.xy.lucky.live;

import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 音视频通话信令服务主类（Spring Boot）。
 * WebSocket 信令服务器由 {@code LiveChatServer} 在应用就绪后启动，
 * 并把 WS 端口经 {@code NacosRegistrationService} 注册进 Nacos，供网关 {@code lb:ws://im-live} 路由。
 * {@code @EnableDubbo} 使 {@code @DubboReference} 生效——通话结束后把 CDR 落到 im-database。
 */
@Slf4j
@SpringBootApplication
@EnableDiscoveryClient
@EnableDubbo
public class ImLiveApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImLiveApplication.class, args);
        log.info("================ IM Live (音视频信令) 启动完成 ================");
    }

}
