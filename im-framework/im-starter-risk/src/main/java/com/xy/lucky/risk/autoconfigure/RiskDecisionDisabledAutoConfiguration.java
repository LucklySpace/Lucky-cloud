package com.xy.lucky.risk.autoconfigure;

import com.xy.lucky.risk.engine.NoopRiskDecider;
import com.xy.lucky.risk.engine.RiskDecider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 风控关闭（{@code lucky.im.risk.enabled=false}）时的兜底装配：注册恒放行的 {@link NoopRiskDecider}。
 * <p>
 * 与 {@link RiskDecisionAutoConfiguration} 的属性条件互斥（enabled=true/缺省 走真引擎），保证任何取值下容器里
 * 都恰有一个 {@link RiskDecider}：im-message/im-auth/im-business/im-oss/im-live 的闸门用
 * {@code @RequiredArgsConstructor} 注入它，此前 disabled 时整个自动配置被跳过 → NoSuchBeanDefinition 启动失败。
 * 不要求 Redis 在类路径上——关风控的模块本就不该被迫拉起 Redis 依赖。
 */
@Slf4j
@AutoConfiguration(after = RiskDecisionAutoConfiguration.class)
@ConditionalOnProperty(prefix = "lucky.im.risk", name = "enabled", havingValue = "false")
public class RiskDecisionDisabledAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RiskDecider.class)
    public RiskDecider noopRiskDecider() {
        log.info("风控已关闭(lucky.im.risk.enabled=false)，装配恒放行的 NoopRiskDecider");
        return new NoopRiskDecider();
    }
}
