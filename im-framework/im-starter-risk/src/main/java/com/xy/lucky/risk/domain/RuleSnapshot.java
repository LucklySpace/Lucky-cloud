package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record RuleSnapshot(
        long version,
        long loadedAtEpochMillis,
        Map<RiskScene, CompiledRateRule[]> rateRules,
        Map<RiskScene, CompiledFeatureRule[]> featureRules,
        CompiledIpRule[] ipRules,
        Map<Long, ActiveBan> userBans,
        RiskProfiles profiles,
        Map<Long, ActivePunishment[]> punishments
) {
    private static final CompiledRateRule[] EMPTY_RULES = new CompiledRateRule[0];
    private static final CompiledFeatureRule[] EMPTY_FEATURE_RULES = new CompiledFeatureRule[0];
    private static final ActivePunishment[] EMPTY_PUNISHMENTS = new ActivePunishment[0];

    public RuleSnapshot {
        EnumMap<RiskScene, CompiledRateRule[]> copied = new EnumMap<>(RiskScene.class);
        rateRules.forEach((scene, rules) -> copied.put(scene, rules.clone()));
        rateRules = Map.copyOf(copied);
        EnumMap<RiskScene, CompiledFeatureRule[]> copiedFeatureRules = new EnumMap<>(RiskScene.class);
        featureRules.forEach((scene, rules) -> copiedFeatureRules.put(scene, rules.clone()));
        featureRules = Map.copyOf(copiedFeatureRules);
        ipRules = ipRules.clone();
        userBans = Map.copyOf(userBans);
        Map<Long, ActivePunishment[]> copiedPunishments = new java.util.HashMap<>(punishments.size());
        punishments.forEach((userId, values) -> copiedPunishments.put(userId, values.clone()));
        punishments = Map.copyOf(copiedPunishments);
    }

    public static RuleSnapshot empty() {
        return new RuleSnapshot(0, System.currentTimeMillis(), Map.of(), Map.of(),
                new CompiledIpRule[0], Map.of(), RiskProfiles.empty(), Map.of());
    }

    public CompiledRateRule[] rules(RiskScene scene) {
        return rateRules.getOrDefault(scene, EMPTY_RULES);
    }

    public CompiledFeatureRule[] featureRules(RiskScene scene) {
        return featureRules.getOrDefault(scene, EMPTY_FEATURE_RULES);
    }

    public ActivePunishment[] punishments(Long userId) {
        return userId == null ? EMPTY_PUNISHMENTS : punishments.getOrDefault(userId, EMPTY_PUNISHMENTS);
    }

    public RiskSnapshotView view() {
        int rateCount = rateRules.values().stream().mapToInt(rules -> rules.length).sum();
        int featureCount = featureRules.values().stream().mapToInt(rules -> rules.length).sum();
        int punishmentCount = punishments.values().stream().mapToInt(values -> values.length).sum();
        return new RiskSnapshotView(version, loadedAtEpochMillis, rateCount, featureCount,
                ipRules.length, profiles.size(), punishmentCount);
    }

    public boolean hasSameRules(RuleSnapshot other) {
        if (other == null || rateRules.size() != other.rateRules.size()) {
            return false;
        }
        for (Map.Entry<RiskScene, CompiledRateRule[]> entry : rateRules.entrySet()) {
            if (!Arrays.equals(entry.getValue(), other.rateRules.get(entry.getKey()))) {
                return false;
            }
        }
        if (featureRules.size() != other.featureRules.size()) {
            return false;
        }
        for (Map.Entry<RiskScene, CompiledFeatureRule[]> entry : featureRules.entrySet()) {
            if (!Arrays.equals(entry.getValue(), other.featureRules.get(entry.getKey()))) {
                return false;
            }
        }
        return Arrays.equals(ipRules, other.ipRules)
                && userBans.equals(other.userBans)
                && profiles.equals(other.profiles)
                && punishmentArraysEqual(punishments, other.punishments);
    }

    private static boolean punishmentArraysEqual(Map<Long, ActivePunishment[]> left,
                                                  Map<Long, ActivePunishment[]> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<Long, ActivePunishment[]> entry : left.entrySet()) {
            if (!Arrays.equals(entry.getValue(), right.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }
}
