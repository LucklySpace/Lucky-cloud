package com.xy.lucky.risk.decider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.risk.domain.ActiveBan;
import com.xy.lucky.risk.domain.ActivePunishment;
import com.xy.lucky.risk.domain.CompiledFeatureRule;
import com.xy.lucky.risk.domain.CompiledIpRule;
import com.xy.lucky.risk.domain.CompiledRateRule;
import com.xy.lucky.risk.domain.FeatureCondition;
import com.xy.lucky.risk.domain.FeatureOperator;
import com.xy.lucky.risk.domain.IpNetwork;
import com.xy.lucky.risk.domain.RateDimension;
import com.xy.lucky.risk.domain.RiskProfile;
import com.xy.lucky.risk.domain.RiskProfiles;
import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.risk.engine.RiskSnapshotSource;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotPayload;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 业务模块侧默认快照来源：读 im-risk 发布到 Redis 的 {@link RiskSnapshotPayload}（JSON），编译成内存
 * {@link RuleSnapshot}。指纹（原始 JSON）不变则跳过重编译，决策热路径只读 volatile 引用、零 Redis。
 */
@Slf4j
public class RedisRiskSnapshotSource implements RiskSnapshotSource {

    /** 与 im-risk 发布端一致的快照键。 */
    public static final String SNAPSHOT_KEY = "im:risk:snapshot";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<RuleSnapshot> current = new AtomicReference<>(RuleSnapshot.empty());
    private volatile String fingerprint = "";

    public RedisRiskSnapshotSource(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public RuleSnapshot current() {
        return current.get();
    }

    /** 从 Redis 拉取并按需重编译；供自动装配的定时器调用。异常时保留旧快照（fail-safe）。 */
    public void refresh() {
        try {
            String raw = redisTemplate.opsForValue().get(SNAPSHOT_KEY);
            if (raw == null || raw.isBlank()) {
                return;
            }
            if (raw.equals(fingerprint)) {
                return;
            }
            RiskSnapshotPayload payload = objectMapper.readValue(raw, RiskSnapshotPayload.class);
            current.set(compile(payload));
            fingerprint = raw;
            log.info("风控快照已从 Redis 加载: version={} rate={} feature={} ip={} profile={} punishment={}",
                    payload.version(), size(payload.rateRules()), size(payload.featureRules()),
                    size(payload.ipRules()), size(payload.profiles()), size(payload.punishments()));
        } catch (Exception exception) {
            log.warn("加载风控快照失败，沿用旧快照: reason={}", exception.getMessage());
        }
    }

    private static RuleSnapshot compile(RiskSnapshotPayload payload) {
        EnumMap<RiskScene, List<CompiledRateRule>> rateBuckets = new EnumMap<>(RiskScene.class);
        for (RiskSnapshotPayload.Rate rate : nullSafe(payload.rateRules())) {
            RiskScene scene = scene(rate.scene());
            if (scene == null) {
                continue;
            }
            rateBuckets.computeIfAbsent(scene, ignored -> new ArrayList<>()).add(new CompiledRateRule(
                    rate.id(), scene, RateDimension.parse(rate.dimension()), rate.threshold(),
                    rate.windowSeconds(), rate.score(), action(rate.action())));
        }
        EnumMap<RiskScene, CompiledRateRule[]> rateRules = new EnumMap<>(RiskScene.class);
        rateBuckets.forEach((scene, list) -> rateRules.put(scene, list.toArray(CompiledRateRule[]::new)));

        EnumMap<RiskScene, List<CompiledFeatureRule>> featureBuckets = new EnumMap<>(RiskScene.class);
        for (RiskSnapshotPayload.Feature feature : nullSafe(payload.featureRules())) {
            RiskScene scene = scene(feature.scene());
            if (scene == null) {
                continue;
            }
            List<FeatureCondition> conditions = new ArrayList<>();
            for (RiskSnapshotPayload.Cond cond : nullSafe(feature.conditions())) {
                conditions.add(new FeatureCondition(cond.feature(), FeatureOperator.parse(cond.operator()), cond.value()));
            }
            featureBuckets.computeIfAbsent(scene, ignored -> new ArrayList<>()).add(new CompiledFeatureRule(
                    feature.id(), feature.code(), scene, conditions.toArray(FeatureCondition[]::new),
                    feature.score(), action(feature.action()), nullSafe(feature.tags())));
        }
        EnumMap<RiskScene, CompiledFeatureRule[]> featureRules = new EnumMap<>(RiskScene.class);
        featureBuckets.forEach((scene, list) -> featureRules.put(scene, list.toArray(CompiledFeatureRule[]::new)));

        List<CompiledIpRule> ipRules = new ArrayList<>();
        for (RiskSnapshotPayload.Ip ip : nullSafe(payload.ipRules())) {
            try {
                ipRules.add(new CompiledIpRule(ip.id(), IpNetwork.parse(ip.cidr()), ip.whitelist(), action(ip.action()), ip.cidr()));
            } catch (RuntimeException ignored) {
                // 忽略非法 IP 规则，不影响其余规则
            }
        }

        Map<Long, ActiveBan> bans = new HashMap<>();
        for (RiskSnapshotPayload.Ban ban : nullSafe(payload.bans())) {
            bans.put(ban.userId(), new ActiveBan(ban.userId(), ban.typeMask()));
        }

        Map<Long, RiskProfile> users = new HashMap<>();
        Map<String, RiskProfile> devices = new HashMap<>();
        Map<String, RiskProfile> ips = new HashMap<>();
        Map<String, RiskProfile> groups = new HashMap<>();
        for (RiskSnapshotPayload.Profile profile : nullSafe(payload.profiles())) {
            RiskProfile compiled = new RiskProfile(profile.score(), nullSafe(profile.tags()));
            switch (profile.type()) {
                case "USER" -> parseLong(profile.key()).ifPresent(id -> users.put(id, compiled));
                case "DEVICE" -> devices.put(profile.key(), compiled);
                case "IP" -> ips.put(profile.key(), compiled);
                case "GROUP" -> groups.put(profile.key(), compiled);
                default -> {
                }
            }
        }

        Map<Long, List<ActivePunishment>> punishmentBuckets = new HashMap<>();
        for (RiskSnapshotPayload.Punishment punishment : nullSafe(payload.punishments())) {
            punishmentBuckets.computeIfAbsent(punishment.userId(), ignored -> new ArrayList<>()).add(
                    new ActivePunishment(punishment.id(), punishment.sceneMask(), action(punishment.action()), punishment.tag()));
        }
        Map<Long, ActivePunishment[]> punishments = new HashMap<>();
        punishmentBuckets.forEach((userId, list) -> punishments.put(userId, list.toArray(ActivePunishment[]::new)));

        return new RuleSnapshot(payload.version(), payload.loadedAtEpochMillis(), rateRules, featureRules,
                ipRules.toArray(CompiledIpRule[]::new), bans,
                new RiskProfiles(users, devices, ips, groups), punishments);
    }

    private static RiskScene scene(String value) {
        try {
            return value == null ? null : RiskScene.valueOf(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static RiskAction action(String value) {
        return RiskAction.valueOf(value);
    }

    private static <T> List<T> nullSafe(List<T> value) {
        return value == null ? List.of() : value;
    }

    private static int size(List<?> value) {
        return value == null ? 0 : value.size();
    }

    private static java.util.Optional<Long> parseLong(String value) {
        try {
            return java.util.Optional.of(Long.parseLong(value));
        } catch (RuntimeException exception) {
            return java.util.Optional.empty();
        }
    }
}
