package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.dto.RiskSubject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 只缓存非正常画像；正常主体不占用堆内存。 */
public record RiskProfiles(
        Map<Long, RiskProfile> users,
        Map<String, RiskProfile> devices,
        Map<String, RiskProfile> ips,
        Map<String, RiskProfile> groups
) {
    public RiskProfiles {
        users = Map.copyOf(users);
        devices = Map.copyOf(devices);
        ips = Map.copyOf(ips);
        groups = Map.copyOf(groups);
    }

    public static RiskProfiles empty() {
        return new RiskProfiles(Map.of(), Map.of(), Map.of(), Map.of());
    }

    public Match match(RiskSubject subject) {
        List<RiskProfile> matched = new ArrayList<>(4);
        add(matched, subject.userId() == null ? null : users.get(subject.userId()));
        add(matched, subject.deviceId() == null ? null : devices.get(subject.deviceId()));
        add(matched, subject.ip() == null ? null : ips.get(subject.ip()));
        String targetId = subject.targetId();
        add(matched, targetId != null && targetId.startsWith("group:") ? groups.get(targetId.substring(6)) : null);
        if (matched.isEmpty()) {
            return Match.NONE;
        }
        int score = 0;
        List<String> tags = new ArrayList<>(8);
        for (RiskProfile profile : matched) {
            score = Math.max(score, profile.score());
            profile.tags().stream().filter(tag -> !tags.contains(tag)).forEach(tags::add);
        }
        return new Match(score, List.copyOf(tags));
    }

    public int size() {
        return users.size() + devices.size() + ips.size() + groups.size();
    }

    private static void add(List<RiskProfile> profiles, RiskProfile profile) {
        if (profile != null) {
            profiles.add(profile);
        }
    }

    public record Match(int score, List<String> tags) {
        private static final Match NONE = new Match(0, List.of());
    }
}
