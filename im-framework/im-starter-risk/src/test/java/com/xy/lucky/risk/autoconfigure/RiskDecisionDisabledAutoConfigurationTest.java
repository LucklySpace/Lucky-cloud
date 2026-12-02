package com.xy.lucky.risk.autoconfigure;

import com.xy.lucky.risk.engine.NoopRiskDecider;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.risk.engine.RiskEngine;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 锁定「关风控=配置开关」：{@code lucky.im.risk.enabled=false} 时容器仍有且仅有一个恒放行的 {@link RiskDecider}，
 * 业务闸门（MessageRiskGuard 等）构造器注入不再 NoSuchBean。
 */
class RiskDecisionDisabledAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    RiskDecisionAutoConfiguration.class, RiskDecisionDisabledAutoConfiguration.class));

    @Test
    void disabledRegistersNoopDeciderThatAlwaysAllows() {
        runner.withPropertyValues("lucky.im.risk.enabled=false").run(context -> {
            assertThat(context).hasSingleBean(RiskDecider.class);
            assertThat(context).doesNotHaveBean(RiskEngine.class);
            assertThat(context.getBean(RiskDecider.class)).isInstanceOf(NoopRiskDecider.class);

            RiskDecision decision = context.getBean(RiskDecider.class).decide(new RiskCheckCommand(
                    "evt-1", RiskScene.MESSAGE_SEND, new RiskSubject(1L, null, null, null, "user:2"),
                    System.currentTimeMillis(), Map.of()));
            assertThat(decision.action()).isEqualTo(RiskAction.ALLOW);
            assertThat(decision.allowed()).isTrue();
        });
    }

    /** 关风控的兜底装配不得抢占：用户/模块自定义的 RiskDecider 仍以其为准。 */
    @Test
    void disabledBacksOffWhenUserDefinesOwnDecider() {
        RiskDecider custom = command -> null;
        runner.withPropertyValues("lucky.im.risk.enabled=false")
                .withBean("customRiskDecider", RiskDecider.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasSingleBean(RiskDecider.class);
                    assertThat(context.getBean(RiskDecider.class)).isSameAs(custom);
                });
    }

    /** enabled=true/缺省时兜底配置不生效，不会与真引擎并存（否则 @ConditionalOnMissingBean 顺序敏感）。 */
    @Test
    void enabledDoesNotRegisterNoopDecider() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RiskDecisionDisabledAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(RiskDecider.class));
    }
}
