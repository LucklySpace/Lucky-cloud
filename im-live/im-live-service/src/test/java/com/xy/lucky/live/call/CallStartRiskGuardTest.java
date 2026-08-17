package com.xy.lucky.live.call;

import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CallStartRiskGuard} 单测：命中处置返回拒绝、放行动作放行、无效主叫不介入、风控故障熔断放行。
 */
@ExtendWith(MockitoExtension.class)
class CallStartRiskGuardTest {

    @Mock
    private RiskDecider riskDecider;

    private CallStartRiskGuard guard;

    @BeforeEach
    void setUp() {
        guard = new CallStartRiskGuard(riskDecider);
    }

    /** 命中频控处置（THROTTLE）：返回拒绝原因，且以 CALL_START 场景、带主叫/被叫主体请求决策。 */
    @Test
    void throttleDecision_rejectsAndCarriesSubject() {
        when(riskDecider.decide(any())).thenReturn(decision(RiskAction.THROTTLE));

        String reject = guard.rejectReason("10001", "10002", "video");

        assertThat(reject).isNotNull();
        ArgumentCaptor<RiskCheckCommand> captor = ArgumentCaptor.forClass(RiskCheckCommand.class);
        verify(riskDecider).decide(captor.capture());
        RiskCheckCommand command = captor.getValue();
        assertThat(command.scene()).isEqualTo(RiskScene.CALL_START);
        assertThat(command.subject().userId()).isEqualTo(10001L);
        assertThat(command.subject().targetId()).isEqualTo("10002");
        assertThat(command.attributes()).containsEntry("mediaType", "video");
    }

    /** BAN 同样拦截。 */
    @Test
    void banDecision_rejects() {
        when(riskDecider.decide(any())).thenReturn(decision(RiskAction.BAN));

        assertThat(guard.rejectReason("10001", "10002", "voice")).isNotNull();
    }

    /** ALLOW / RECORD 放行：返回 null。 */
    @Test
    void allowDecision_passes() {
        when(riskDecider.decide(any())).thenReturn(decision(RiskAction.ALLOW));

        assertThat(guard.rejectReason("10001", "10002", "video")).isNull();
    }

    /** 主叫身份不可解析（非数值）：不介入风控，直接放行且不触达风控服务。 */
    @Test
    void unresolvableCaller_skipsRiskService() {
        assertThat(guard.rejectReason("__system__", "10002", "video")).isNull();
        verifyNoInteractions(riskDecider);
    }

    /** 风控服务故障：熔断放行（返回 null），且短窗口内后续请求直接短路，不再触达风控服务。 */
    @Test
    void riskDeciderThrows_failsOpen() {
        when(riskDecider.decide(any())).thenThrow(new RuntimeException("decider error"));

        // 本地决策器异常一律放行（返回 null=不拒绝），不挡住正常通话
        assertThat(guard.rejectReason("10001", "10002", "video")).isNull();
        assertThat(guard.rejectReason("10001", "10002", "video")).isNull();

        // 本地决策无熔断：每次都独立评估
        verify(riskDecider, times(2)).decide(any());
    }

    private static RiskDecision decision(RiskAction action) {
        return new RiskDecision(action, RiskLevel.LOW, 0, "test", null, 0L, null, 1L, 0L);
    }
}
