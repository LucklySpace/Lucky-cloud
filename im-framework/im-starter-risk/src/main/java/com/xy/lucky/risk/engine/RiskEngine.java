package com.xy.lucky.risk.engine;

import com.xy.lucky.risk.config.RiskProperties;
import com.xy.lucky.risk.domain.ActiveBan;
import com.xy.lucky.risk.domain.ActivePunishment;
import com.xy.lucky.risk.domain.CompiledFeatureRule;
import com.xy.lucky.risk.domain.CompiledIpRule;
import com.xy.lucky.risk.domain.CompiledRateRule;
import com.xy.lucky.risk.domain.IpNetwork;
import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.risk.domain.RiskProfiles;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 风控决策引擎（进程内、零 RPC）。规则快照由 {@link RiskSnapshotSource} 提供（业务模块侧读 Redis 快照，
 * im-risk 侧读本地 DB 快照），决策后事件交给 {@link RiskDecisionListener}（默认发布到 Redis 由 im-risk 落库）。
 * 评估逻辑与热路径优化与原 im-risk 引擎一致：处罚→封禁→IP名单→频控/特征/画像，短路即返回。
 */
public class RiskEngine implements RiskDecider {

    private final RiskSnapshotSource snapshotSource;
    private final RiskCounter counter;
    private final RiskDecisionListener listener;
    private final RiskProperties properties;
    private final Timer decisionTimer;
    private final Counter degradedCounter;

    public RiskEngine(RiskSnapshotSource snapshotSource,
                      RiskCounter counter,
                      RiskDecisionListener listener,
                      RiskProperties properties,
                      MeterRegistry meterRegistry) {
        this.snapshotSource = snapshotSource;
        this.counter = counter;
        this.listener = listener;
        this.properties = properties;
        this.decisionTimer = Timer.builder("im.risk.decision").publishPercentileHistogram().register(meterRegistry);
        this.degradedCounter = Counter.builder("im.risk.decision.degraded").register(meterRegistry);
    }

    @Override
    public RiskDecision decide(RiskCheckCommand command) {
        Objects.requireNonNull(command, "风控请求不能为空");
        Objects.requireNonNull(command.scene(), "风控场景不能为空");
        Objects.requireNonNull(command.subject(), "风控主体不能为空");
        if (!hasText(command.eventId())) {
            throw new IllegalArgumentException("风控事件 ID 不能为空");
        }
        if (command.eventId().length() > 64) {
            throw new IllegalArgumentException("风控事件 ID 不能超过 64 个字符");
        }
        validateSubject(command.subject());

        long started = System.nanoTime();
        RuleSnapshot snapshot = snapshotSource.current();
        RiskDecision decision = properties.enabled()
                ? evaluate(command, snapshot, started)
                : decision(RiskAction.ALLOW, RiskLevel.NONE, 0, "RISK_DISABLED",
                List.of(), 0, List.of(), snapshot.version(), started);
        decisionTimer.record(System.nanoTime() - started, TimeUnit.NANOSECONDS);
        listener.onDecision(command, decision);
        return decision;
    }

    private RiskDecision evaluate(RiskCheckCommand command, RuleSnapshot snapshot, long started) {
        RiskSubject subject = command.subject();
        String ip = subject.ip();

        ActivePunishment strongestPunishment = null;
        for (ActivePunishment punishment : snapshot.punishments(subject.userId())) {
            if (punishment.matches(command.scene())
                    && (strongestPunishment == null || punishment.action().severity() > strongestPunishment.action().severity())) {
                strongestPunishment = punishment;
            }
        }
        if (strongestPunishment != null) {
            return decision(strongestPunishment.action(), levelOf(strongestPunishment.action()),
                    strongestPunishment.action().severity(), "ACTIVE_PUNISHMENT",
                    List.of(strongestPunishment.tag()), 0, List.of(strongestPunishment.id()),
                    snapshot.version(), started);
        }

        ActiveBan ban = subject.userId() == null ? null : snapshot.userBans().get(subject.userId());
        if (ban != null && ban.blocks(banType(command.scene()))) {
            return decision(RiskAction.BAN, RiskLevel.CRITICAL, 100, "USER_BANNED",
                    List.of("USER_BANNED"), 0, List.of(), snapshot.version(), started);
        }

        long ipv4Address = parseIpv4(ip);
        byte[] ipv6Address = parseIpv6(ip);
        if (ipv4Address >= 0 || ipv6Address != null) {
            for (CompiledIpRule rule : snapshot.ipRules()) {
                if (rule.whitelist() && contains(rule, ipv4Address, ipv6Address)) {
                    return decision(RiskAction.ALLOW, RiskLevel.NONE, 0, "IP_WHITELIST",
                            List.of("IP_WHITELIST"), 0, List.of(rule.id()), snapshot.version(), started);
                }
            }
        }

        if (ipv4Address >= 0 || ipv6Address != null) {
            for (CompiledIpRule rule : snapshot.ipRules()) {
                if (!rule.whitelist() && contains(rule, ipv4Address, ipv6Address)) {
                    return decision(rule.action(), levelOf(rule.action()), rule.action().severity(), "IP_BLACKLIST",
                            List.of("IP_BLACKLIST"), 0, List.of(rule.id()), snapshot.version(), started);
                }
            }
        }

        return evaluateRateRules(command, snapshot, started);
    }

    private RiskDecision evaluateRateRules(RiskCheckCommand command, RuleSnapshot snapshot, long started) {
        CompiledRateRule[] rules = snapshot.rules(command.scene());
        RiskProfiles.Match profile = snapshot.profiles().match(command.subject());
        RiskAction strongest = RiskAction.ALLOW;
        int score = profile.score();
        long retryAfterMillis = 0;
        List<Long> matches = new ArrayList<>(4);
        List<String> tags = new ArrayList<>(profile.tags());
        boolean featureMatched = false;
        for (CompiledFeatureRule rule : snapshot.featureRules(command.scene())) {
            if (!rule.matches(command.attributes())) {
                continue;
            }
            featureMatched = true;
            matches.add(rule.id());
            score = Math.min(100, score + rule.score());
            strongest = stronger(strongest, rule.action());
            addTags(tags, rule.tags());
        }

        List<String> counterKeys = new ArrayList<>(rules.length);
        List<CompiledRateRule> countedRules = new ArrayList<>(rules.length);
        int[] windows = new int[rules.length];
        int counterCount = 0;
        for (CompiledRateRule rule : rules) {
            String subjectKey = rule.dimension().subjectKey(command);
            if (subjectKey == null) {
                continue;
            }
            counterKeys.add(counterKey(rule, subjectKey));
            countedRules.add(rule);
            windows[counterCount++] = rule.windowSeconds();
        }
        if (counterCount != windows.length) {
            windows = java.util.Arrays.copyOf(windows, counterCount);
        }
        boolean rateMatched = false;
        try {
            long[] counts = counter.incrementOnce(command.eventId(), counterKeys, windows);
            for (int index = 0; index < counts.length; index++) {
                CompiledRateRule rule = countedRules.get(index);
                if (counts[index] <= rule.threshold()) {
                    continue;
                }
                rateMatched = true;
                matches.add(rule.id());
                score = Math.min(100, score + rule.score());
                strongest = stronger(strongest, rule.action());
                retryAfterMillis = Math.max(retryAfterMillis, rule.windowSeconds() * 1_000L);
            }
        } catch (RuntimeException exception) {
            degradedCounter.increment();
            if (command.scene() == RiskScene.LOGIN && properties.failClosedForLogin()) {
                return decision(RiskAction.CHALLENGE, RiskLevel.HIGH, Math.max(score, 70), "COUNTER_UNAVAILABLE",
                        List.of("COUNTER_UNAVAILABLE"), 0, List.of(), snapshot.version(), started);
            }
            return decision(RiskAction.RECORD, RiskLevel.LOW, Math.max(score, 20), "COUNTER_DEGRADED",
                    List.of("COUNTER_DEGRADED"), 0, List.of(), snapshot.version(), started);
        }

        strongest = stronger(strongest, actionForScore(score, command.scene()));
        if (rateMatched) {
            addTag(tags, "RATE_LIMIT");
        }
        String reasonCode;
        if (rateMatched) {
            reasonCode = "RATE_LIMIT_EXCEEDED";
        } else if (featureMatched) {
            reasonCode = "FEATURE_RULE_MATCHED";
        } else if (profile.score() > 0) {
            reasonCode = "RISK_PROFILE_MATCHED";
        } else {
            reasonCode = rules.length == 0 ? "NO_RULE_MATCHED" : "BELOW_THRESHOLD";
        }
        return decision(strongest, levelOf(strongest), score, reasonCode, tags, retryAfterMillis,
                matches, snapshot.version(), started);
    }

    private static String counterKey(CompiledRateRule rule, String subjectKey) {
        return "im:risk:counter:" + rule.scene().name() + ':' + rule.id() + ':' + subjectKey;
    }

    private static boolean contains(CompiledIpRule rule, long ipv4Address, byte[] ipv6Address) {
        return ipv4Address >= 0 ? rule.network().contains(ipv4Address) : rule.network().contains(ipv6Address);
    }

    private static long parseIpv4(String ip) {
        if (!hasText(ip) || ip.indexOf(':') >= 0) {
            return -1;
        }
        try {
            return Integer.toUnsignedLong(IpNetwork.parseAddress(ip));
        } catch (IllegalArgumentException ignored) {
            return -1;
        }
    }

    private static byte[] parseIpv6(String ip) {
        if (!hasText(ip) || ip.indexOf(':') < 0) {
            return null;
        }
        try {
            return IpNetwork.parseIpv6Address(ip);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static short banType(RiskScene scene) {
        return switch (scene) {
            case LOGIN, SMS_SEND -> 1;
            case MESSAGE_SEND, FRIEND_REQUEST, GROUP_INVITE, CALL_START, REPORT_SUBMIT -> 2;
            case GROUP_CREATE -> 3;
            case FILE_UPLOAD -> 4;
        };
    }

    private static RiskLevel levelOf(RiskAction action) {
        return switch (action) {
            case ALLOW -> RiskLevel.NONE;
            case RECORD -> RiskLevel.LOW;
            case CHALLENGE, REVIEW -> RiskLevel.MEDIUM;
            case THROTTLE, REJECT -> RiskLevel.HIGH;
            case BAN -> RiskLevel.CRITICAL;
        };
    }

    private static RiskDecision decision(RiskAction action, RiskLevel level, int score, String reasonCode,
                                         List<String> tags, long retryAfterMillis, List<Long> ruleIds,
                                         long snapshotVersion, long started) {
        return new RiskDecision(
                action,
                level,
                Math.max(0, Math.min(100, score)),
                reasonCode,
                tags,
                retryAfterMillis,
                ruleIds,
                snapshotVersion,
                TimeUnit.NANOSECONDS.toMicros(System.nanoTime() - started)
        );
    }

    private static RiskAction actionForScore(int score, RiskScene scene) {
        if (score >= 90) {
            return scene == RiskScene.LOGIN || scene == RiskScene.SMS_SEND
                    ? RiskAction.CHALLENGE : RiskAction.REJECT;
        }
        if (score >= 70) {
            return scene == RiskScene.LOGIN || scene == RiskScene.SMS_SEND
                    ? RiskAction.CHALLENGE : RiskAction.REVIEW;
        }
        if (score >= 50) {
            return RiskAction.THROTTLE;
        }
        return score >= 20 ? RiskAction.RECORD : RiskAction.ALLOW;
    }

    private static RiskAction stronger(RiskAction left, RiskAction right) {
        return right.severity() > left.severity() ? right : left;
    }

    private static void addTags(List<String> target, List<String> values) {
        values.forEach(value -> addTag(target, value));
    }

    private static void addTag(List<String> target, String value) {
        if (hasText(value) && !target.contains(value)) {
            target.add(value);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static void validateSubject(RiskSubject subject) {
        validateLength(subject.account(), 256, "账号");
        validateLength(subject.deviceId(), 128, "设备 ID");
        validateLength(subject.ip(), 64, "IP");
        validateLength(subject.targetId(), 128, "目标 ID");
    }

    private static void validateLength(String value, int maxLength, String fieldName) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " 不能超过 " + maxLength + " 个字符");
        }
    }
}
