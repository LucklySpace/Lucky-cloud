package com.xy.lucky.gateway.lb;

import com.xy.lucky.gateway.gray.GrayProperties;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * 默认负载均衡客户端配置:把灰度筛选织入 {@link ServiceInstanceListSupplier} 委托链。
 *
 * <p>经启动类 {@code @LoadBalancerClients(defaultConfiguration = GrayLoadBalancerConfig.class)} 注册,对所有
 * {@code lb://} 服务生效——包括 im-connect:其 {@code @LoadBalancerClient} 仅覆盖 LoadBalancer bean、不覆盖
 * supplier,故灰度筛选与 broker 亲和自然叠加(先按灰度裁剪实例,再在结果内做 broker 亲和/最少连接)。
 *
 * <p>本类<b>不加</b> {@code @Configuration},避免被主应用 {@code @ComponentScan} 收编导致 supplier 泄漏为
 * 全局 bean;仅由 Spring Cloud 的 LoadBalancer 子上下文按需实例化(与既有 {@code NacosWebsocketClusterChooseRule}
 * 的用法一致)。{@link GrayProperties} 为主上下文 bean,子上下文以父上下文可见性注入。
 */
public class GrayLoadBalancerConfig {

    @Bean
    public ServiceInstanceListSupplier grayServiceInstanceListSupplier(
            ConfigurableApplicationContext context, GrayProperties grayProperties) {
        ServiceInstanceListSupplier delegate = ServiceInstanceListSupplier.builder()
                .withDiscoveryClient()
                .withCaching()
                .build(context);
        return new GrayServiceInstanceListSupplier(delegate, grayProperties);
    }
}
