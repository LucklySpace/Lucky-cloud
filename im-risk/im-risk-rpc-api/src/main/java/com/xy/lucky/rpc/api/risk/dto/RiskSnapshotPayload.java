package com.xy.lucky.rpc.api.risk.dto;

import java.io.Serializable;
import java.util.List;

/**
 * 风控规则快照的传输契约：im-risk 从 DB 编译出快照后序列化发布到 Redis，
 * im-starter-risk 在各业务模块反序列化并编译成内存决策快照。字段均为扁平值，便于 JSON 化。
 */
public record RiskSnapshotPayload(
        long version,
        long loadedAtEpochMillis,
        List<Rate> rateRules,
        List<Feature> featureRules,
        List<Ip> ipRules,
        List<Ban> bans,
        List<Profile> profiles,
        List<Punishment> punishments
) implements Serializable {

    public record Rate(long id, String scene, String dimension, int threshold, int windowSeconds,
                       int score, String action) implements Serializable {
    }

    public record Cond(String feature, String operator, String value) implements Serializable {
    }

    public record Feature(long id, String code, String scene, List<Cond> conditions, int score,
                          String action, List<String> tags) implements Serializable {
    }

    public record Ip(long id, String cidr, boolean whitelist, String action) implements Serializable {
    }

    public record Ban(long userId, int typeMask) implements Serializable {
    }

    public record Profile(String type, String key, int score, List<String> tags) implements Serializable {
    }

    public record Punishment(long id, long userId, long sceneMask, String action, String tag) implements Serializable {
    }
}
