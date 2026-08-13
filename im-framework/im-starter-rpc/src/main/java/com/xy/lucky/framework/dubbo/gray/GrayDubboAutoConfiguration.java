package com.xy.lucky.framework.dubbo.gray;

import org.apache.dubbo.config.ProviderConfig;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 灰度 / 金丝雀 Dubbo 装配:注册 provider 打标处理器。
 *
 * <p>{@code LUCKY_GRAY_VERSION} 由部署 env 注入(默认空=稳定版);为空时处理器空转,零行为变化。
 * consumer 侧的请求打标由 {@link GrayTagRoutingFilter}(Dubbo SPI 激活)负责,无需 Spring 装配。
 */
@AutoConfiguration
@ConditionalOnClass(ProviderConfig.class)
public class GrayDubboAutoConfiguration {

    /** BeanPostProcessor 需静态声明,避免过早实例化配置类。 */
    @Bean
    static GrayProviderTagBeanPostProcessor grayProviderTagBeanPostProcessor(Environment environment) {
        return new GrayProviderTagBeanPostProcessor(environment.getProperty("LUCKY_GRAY_VERSION", ""));
    }
}
