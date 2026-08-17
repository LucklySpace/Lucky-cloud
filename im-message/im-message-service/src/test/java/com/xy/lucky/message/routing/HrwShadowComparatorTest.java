package com.xy.lucky.message.routing;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 影子对账:分类口径正确(hit/miss/split/no-prediction/predicted-offline/offline-agreed)、按 outcome 计数、
 * 且<b>纯打点不影响任何投递状态</b>。
 */
class HrwShadowComparatorTest {

    @Test
    void classifyHitSingleWhenPredictedIsTheOnlyBroker() {
        assertThat(HrwShadowComparator.classify("b1", Set.of("b1")))
                .isEqualTo(HrwShadowComparator.Outcome.HIT_SINGLE);
    }

    @Test
    void classifyHitMultiWhenPredictedIsOneOfSeveral() {
        assertThat(HrwShadowComparator.classify("b1", Set.of("b1", "b2")))
                .isEqualTo(HrwShadowComparator.Outcome.HIT_MULTI);
    }

    @Test
    void classifyMissWhenOnlineButPredictedElsewhere() {
        assertThat(HrwShadowComparator.classify("b1", Set.of("b2", "b3")))
                .isEqualTo(HrwShadowComparator.Outcome.MISS_ELSEWHERE);
    }

    @Test
    void classifyNoPredictionWhenPredictedNullButOnline() {
        assertThat(HrwShadowComparator.classify(null, Set.of("b2")))
                .isEqualTo(HrwShadowComparator.Outcome.NO_PREDICTION);
    }

    @Test
    void classifyPredictedOnlineButUserOffline() {
        assertThat(HrwShadowComparator.classify("b1", Set.of()))
                .isEqualTo(HrwShadowComparator.Outcome.PREDICTED_ONLINE_BUT_OFFLINE);
        assertThat(HrwShadowComparator.classify("b1", null))
                .isEqualTo(HrwShadowComparator.Outcome.PREDICTED_ONLINE_BUT_OFFLINE);
    }

    @Test
    void classifyOfflineAgreedWhenBothOffline() {
        assertThat(HrwShadowComparator.classify(null, Set.of()))
                .isEqualTo(HrwShadowComparator.Outcome.OFFLINE_AGREED);
    }

    @Test
    void recordIncrementsTaggedCounterByOutcome() {
        ConnectNodeRegistry registry = mock(ConnectNodeRegistry.class);
        when(registry.preferredBrokerId("u-hit")).thenReturn("b1");
        when(registry.preferredBrokerId("u-miss")).thenReturn("bX");
        MeterRegistry meters = new SimpleMeterRegistry();
        HrwShadowComparator comparator = new HrwShadowComparator(registry, meters);

        comparator.record("u-hit", Set.of("b1"));            // hit_single
        comparator.record("u-miss", Set.of("b1", "b2"));     // miss_elsewhere

        assertThat(counter(meters, "hit_single")).isEqualTo(1.0);
        assertThat(counter(meters, "miss_elsewhere")).isEqualTo(1.0);
        assertThat(counter(meters, "hit_multi")).isZero();
    }

    @Test
    void recordSwallowsExceptionsToNeverBreakDispatch() {
        ConnectNodeRegistry registry = mock(ConnectNodeRegistry.class);
        when(registry.preferredBrokerId("boom")).thenThrow(new RuntimeException("kaboom"));
        HrwShadowComparator comparator = new HrwShadowComparator(registry, new SimpleMeterRegistry());
        // 不抛异常即通过
        comparator.record("boom", Set.of("b1"));
    }

    private static double counter(MeterRegistry meters, String outcome) {
        return meters.get("im_message_hrw_shadow_total").tag("outcome", outcome).counter().count();
    }
}
