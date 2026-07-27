package com.xy.lucky.gateway;

import com.xy.lucky.gateway.lb.GrayLoadBalancerConfig;
import com.xy.lucky.gateway.lb.NacosWebsocketClusterChooseRule;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;

/**
 * Lucky-cloud 网关服务启动类
 * 职责：负责全局路由转发、安全校验、灰度发布及流量监控。
 *
 * <p>{@code defaultConfiguration = GrayLoadBalancerConfig.class}：为所有 {@code lb://} 服务织入灰度实例筛选;
 * im-connect 额外用 {@code NacosWebsocketClusterChooseRule} 覆盖 LoadBalancer(broker 亲和),二者叠加生效。
 */
@EnableDiscoveryClient
@LoadBalancerClients(
        defaultConfiguration = {GrayLoadBalancerConfig.class},
        value = {@LoadBalancerClient(value = "im-connect", configuration = {NacosWebsocketClusterChooseRule.class})}
)
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class ImGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImGatewayApplication.class, args);
    }

}
