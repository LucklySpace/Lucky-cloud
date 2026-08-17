package com.xy.lucky.risk.engine;

import com.xy.lucky.risk.config.RiskProperties;
import com.xy.lucky.risk.domain.ActivePunishment;
import com.xy.lucky.risk.domain.CompiledIpRule;
import com.xy.lucky.risk.domain.CompiledRateRule;
import com.xy.lucky.risk.domain.RateDimension;
import com.xy.lucky.risk.domain.RiskProfiles;
import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 锁定 im-starter-risk 进程内决策器：本地评估、无 Redis/RPC。 */
class RiskEngineTest {

    private static final RiskProperties PROPS = new RiskProperties(true, null, 0, 0, null, 0, false);

    private RiskEngine engine(RuleSnapshot snapshot, RiskCounter counter) {
        return new RiskEngine(() -> snapshot, counter, RiskDecisionListener.NOOP, PROPS, new SimpleMeterRegistry());
    }

    private RiskCheckCommand command(Long userId) {
        return new RiskCheckCommand("evt-" + userId, RiskScene.MESSAGE_SEND,
                new RiskSubject(userId, null, null, null, "user:9"), System.currentTimeMillis(), Map.of());
    }

    @Test
    void emptySnapshotAllows() {
        RiskDecision decision = engine(RuleSnapshot.empty(), (event, keys, windows) -> new long[keys.size()])
                .decide(command(1L));
        assertThat(decision.action()).isEqualTo(RiskAction.ALLOW);
        assertThat(decision.allowed()).isTrue();
    }

    @Test
    void activePunishmentShortCircuits() {
        long mask = 1L << RiskScene.MESSAGE_SEND.ordinal();
        RuleSnapshot snapshot = new RuleSnapshot(1, System.currentTimeMillis(), Map.of(), Map.of(),
                new CompiledIpRule[0], Map.of(), RiskProfiles.empty(),
                Map.of(1L, new ActivePunishment[]{new ActivePunishment(99, mask, RiskAction.REJECT, "MUTE")}));
        RiskDecision decision = engine(snapshot, (event, keys, windows) -> new long[keys.size()]).decide(command(1L));
        assertThat(decision.action()).isEqualTo(RiskAction.REJECT);
        assertThat(decision.reasonCode()).isEqualTo("ACTIVE_PUNISHMENT");
    }

    @Test
    void rateRuleOverThresholdIntercepts() {
        CompiledRateRule rule = new CompiledRateRule(1, RiskScene.MESSAGE_SEND, RateDimension.USER,
                5, 10, 50, RiskAction.THROTTLE);
        RuleSnapshot snapshot = new RuleSnapshot(1, System.currentTimeMillis(),
                Map.of(RiskScene.MESSAGE_SEND, new CompiledRateRule[]{rule}), Map.of(),
                new CompiledIpRule[0], Map.of(), RiskProfiles.empty(), Map.of());
        // 计数返回超过阈值(6 > 5)
        RiskDecision decision = engine(snapshot, (event, keys, windows) -> {
            long[] counts = new long[keys.size()];
            java.util.Arrays.fill(counts, 6);
            return counts;
        }).decide(command(2L));
        assertThat(decision.action()).isEqualTo(RiskAction.THROTTLE);
        assertThat(decision.riskTags()).contains("RATE_LIMIT");
    }

    @Test
    void counterFailureFailsOpenForMessage() {
        CompiledRateRule rule = new CompiledRateRule(1, RiskScene.MESSAGE_SEND, RateDimension.USER,
                5, 10, 50, RiskAction.THROTTLE);
        RuleSnapshot snapshot = new RuleSnapshot(1, System.currentTimeMillis(),
                Map.of(RiskScene.MESSAGE_SEND, new CompiledRateRule[]{rule}), Map.of(),
                new CompiledIpRule[0], Map.of(), RiskProfiles.empty(), Map.of());
        RiskDecision decision = engine(snapshot, (event, keys, windows) -> {
            throw new IllegalStateException("redis down");
        }).decide(command(3L));
        // 非登录场景计数不可用 → 记录降级放行，不拦截主链路
        assertThat(decision.action()).isEqualTo(RiskAction.RECORD);
        assertThat(decision.reasonCode()).isEqualTo("COUNTER_DEGRADED");
    }
}
