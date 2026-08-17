package com.xy.lucky.risk.engine;

import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.risk.repository.RiskRuleRepository;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
@RequiredArgsConstructor
public class RuleSnapshotManager implements RiskSnapshotSource {

    private final RiskRuleRepository repository;
    private final AtomicReference<RuleSnapshot> current = new AtomicReference<>(RuleSnapshot.empty());
    private final AtomicLong versionSequence = new AtomicLong();
    private final AtomicLong repositoryRevision = new AtomicLong(Long.MIN_VALUE);

    @PostConstruct
    public void initialize() {
        reload();
    }

    @Scheduled(fixedDelayString = "${lucky.im.risk.snapshot-refresh-interval:3s}")
    public RiskSnapshotView refreshIfChanged() {
        long observedRevision = repository.revision();
        if (observedRevision == repositoryRevision.get()) {
            return current.get().view();
        }
        return reload(observedRevision, false);
    }

    /** 管理端显式重载必须绕过 revision 判断，用于故障恢复和人工校验。 */
    public RiskSnapshotView reload() {
        return reload(repository.revision(), true);
    }

    private synchronized RiskSnapshotView reload(long observedRevision, boolean force) {
        if (!force && observedRevision == repositoryRevision.get() && current.get().version() > 0) {
            return current.get().view();
        }
        long version = versionSequence.get() + 1;
        RuleSnapshot loaded = repository.load(version);
        RuleSnapshot previous = current.get();
        repositoryRevision.set(observedRevision);
        if (previous.version() > 0 && previous.hasSameRules(loaded)) {
            return previous.view();
        }
        current.set(loaded);
        versionSequence.incrementAndGet();
        log.info("风控快照加载完成: version={} rateRules={} featureRules={} ipRules={} profiles={} punishments={}",
                version, loaded.view().rateRuleCount(), loaded.view().featureRuleCount(),
                loaded.view().ipRuleCount(), loaded.view().profileCount(), loaded.view().punishmentCount());
        return loaded.view();
    }

    public RuleSnapshot current() {
        return current.get();
    }
}
