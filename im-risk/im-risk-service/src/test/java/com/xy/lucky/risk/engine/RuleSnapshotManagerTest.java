package com.xy.lucky.risk.engine;

import com.xy.lucky.risk.domain.CompiledIpRule;
import com.xy.lucky.risk.domain.CompiledRateRule;
import com.xy.lucky.risk.domain.CompiledFeatureRule;
import com.xy.lucky.risk.domain.FeatureCondition;
import com.xy.lucky.risk.domain.FeatureOperator;
import com.xy.lucky.risk.domain.RateDimension;
import com.xy.lucky.risk.domain.RiskProfiles;
import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.risk.repository.RiskRuleRepository;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuleSnapshotManagerTest {

    @Test
    void shouldKeepSnapshotVersionWhenRulesHaveNotChanged() {
        RiskRuleRepository repository = mock(RiskRuleRepository.class);
        RuleSnapshot first = snapshot(1, 10);
        RuleSnapshot unchanged = snapshot(2, 10);
        when(repository.load(1)).thenReturn(first);
        when(repository.load(2)).thenReturn(unchanged);
        RuleSnapshotManager manager = new RuleSnapshotManager(repository);

        RiskSnapshotView initialView = manager.reload();
        RiskSnapshotView reloadedView = manager.reload();

        assertThat(initialView.version()).isEqualTo(1);
        assertThat(reloadedView.version()).isEqualTo(1);
        assertThat(manager.current()).isSameAs(first);
    }

    @Test
    void shouldPublishNewSnapshotWhenRulesChange() {
        RiskRuleRepository repository = mock(RiskRuleRepository.class);
        when(repository.load(1)).thenReturn(snapshot(1, 10));
        when(repository.load(2)).thenReturn(snapshot(2, 20));
        RuleSnapshotManager manager = new RuleSnapshotManager(repository);

        manager.reload();
        RiskSnapshotView reloadedView = manager.reload();

        assertThat(reloadedView.version()).isEqualTo(2);
        assertThat(manager.current().rules(RiskScene.MESSAGE_SEND)[0].threshold()).isEqualTo(20);
    }

    @Test
    void structurallyEqualFeatureRulesShouldNotRotateSnapshot() {
        RiskRuleRepository repository = mock(RiskRuleRepository.class);
        RuleSnapshot first = snapshotWithFeature(1);
        RuleSnapshot sameContent = snapshotWithFeature(2);
        when(repository.load(1)).thenReturn(first);
        when(repository.load(2)).thenReturn(sameContent);
        RuleSnapshotManager manager = new RuleSnapshotManager(repository);

        manager.reload();
        RiskSnapshotView view = manager.reload();

        assertThat(view.version()).isEqualTo(1);
        assertThat(manager.current()).isSameAs(first);
    }

    @Test
    void scheduledRefreshSkipsFullSnapshotLoadWhenRevisionIsUnchanged() {
        RiskRuleRepository repository = mock(RiskRuleRepository.class);
        when(repository.revision()).thenReturn(100L);
        when(repository.load(1)).thenReturn(snapshot(1, 10));
        RuleSnapshotManager manager = new RuleSnapshotManager(repository);

        manager.reload();
        manager.refreshIfChanged();
        manager.refreshIfChanged();

        verify(repository, times(1)).load(1);
        assertThat(manager.current().version()).isEqualTo(1);
    }

    private static RuleSnapshot snapshot(long version, int threshold) {
        CompiledRateRule rule = new CompiledRateRule(
                1, RiskScene.MESSAGE_SEND, RateDimension.USER, threshold, 10, 50, RiskAction.THROTTLE);
        return new RuleSnapshot(version, version, Map.of(RiskScene.MESSAGE_SEND, new CompiledRateRule[]{rule}),
                Map.of(), new CompiledIpRule[0], Map.of(), RiskProfiles.empty(), Map.of());
    }

    private static RuleSnapshot snapshotWithFeature(long version) {
        CompiledFeatureRule rule = new CompiledFeatureRule(
                2, "URL_SIGNAL", RiskScene.MESSAGE_SEND,
                new FeatureCondition[]{new FeatureCondition("hasUrl", FeatureOperator.EQ, "true")},
                20, RiskAction.RECORD, java.util.List.of("URL_PRESENT"));
        return new RuleSnapshot(version, version, Map.of(),
                Map.of(RiskScene.MESSAGE_SEND, new CompiledFeatureRule[]{rule}),
                new CompiledIpRule[0], Map.of(), RiskProfiles.empty(), Map.of());
    }
}
