package com.xy.lucky.risk.engine;

import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;

import java.util.List;

/**
 * 风控关闭（{@code lucky.im.risk.enabled=false}）时的空实现：恒放行、不读快照、不计数、不发审计。
 * <p>
 * 存在的意义是让各业务模块的闸门（MessageRiskGuard / LoginRiskGuard / FileUploadRiskGuard 等）
 * 用构造器注入 {@link RiskDecider} 时，在风控关闭的环境里也能正常装配，而不是 NoSuchBeanDefinition 启动失败——
 * 「关风控」应当是配置开关，而不是要求业务模块随之改代码。
 */
public final class NoopRiskDecider implements RiskDecider {

    /** 与 {@code RiskEngine} 的放行口径一致：ALLOW/NONE/0 分，reasonCode 标明来源便于排障。 */
    static final String REASON_DISABLED = "RISK_DISABLED";

    @Override
    public RiskDecision decide(RiskCheckCommand command) {
        return new RiskDecision(RiskAction.ALLOW, RiskLevel.NONE, 0, REASON_DISABLED,
                List.of(), 0L, List.of(), 0L, 0L);
    }
}
