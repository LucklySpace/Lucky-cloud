package com.xy.lucky.risk.publish;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.risk.domain.ActiveBan;
import com.xy.lucky.risk.domain.ActivePunishment;
import com.xy.lucky.risk.domain.CompiledFeatureRule;
import com.xy.lucky.risk.domain.CompiledIpRule;
import com.xy.lucky.risk.domain.CompiledRateRule;
import com.xy.lucky.risk.domain.FeatureCondition;
import com.xy.lucky.risk.domain.RiskProfile;
import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.risk.decider.RedisRiskSnapshotSource;
import com.xy.lucky.risk.engine.RuleSnapshotManager;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotPayload;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 把 im-risk 从 DB 编译出的规则快照序列化发布到 Redis（键 {@code im:risk:snapshot}），供各业务模块
 * 内嵌的 im-starter-risk 本地读取并评估，实现热路径零 RPC。仅在快照版本变化时发布。
 */
@Slf4j
@Component
public class RiskSnapshotPublisher {

    private static final String SNAPSHOT_KEY = RedisRiskSnapshotSource.SNAPSHOT_KEY;

    private final RuleSnapshotManager snapshotManager;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile long publishedVersion = -1;

    public RiskSnapshotPublisher(RuleSnapshotManager snapshotManager, StringRedisTemplate redisTemplate) {
        this.snapshotManager = snapshotManager;
        this.redisTemplate = redisTemplate;
    }

    @Scheduled(fixedDelayString = "${lucky.im.risk.snapshot-publish-interval:3s}")
    public void publishIfChanged() {
        RuleSnapshot snapshot = snapshotManager.current();
        if (snapshot.version() == publishedVersion) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(SNAPSHOT_KEY, objectMapper.writeValueAsString(toPayload(snapshot)));
            publishedVersion = snapshot.version();
            log.info("风控快照已发布到 Redis: version={}", snapshot.version());
        } catch (Exception exception) {
            log.warn("发布风控快照到 Redis 失败，下轮重试: reason={}", exception.getMessage());
        }
    }

    private static RiskSnapshotPayload toPayload(RuleSnapshot snapshot) {
        List<RiskSnapshotPayload.Rate> rates = new ArrayList<>();
        snapshot.rateRules().forEach((scene, rules) -> {
            for (CompiledRateRule rule : rules) {
                rates.add(new RiskSnapshotPayload.Rate(rule.id(), scene.name(), rule.dimension().name(),
                        rule.threshold(), rule.windowSeconds(), rule.score(), rule.action().name()));
            }
        });

        List<RiskSnapshotPayload.Feature> features = new ArrayList<>();
        snapshot.featureRules().forEach((scene, rules) -> {
            for (CompiledFeatureRule rule : rules) {
                List<RiskSnapshotPayload.Cond> conds = new ArrayList<>();
                for (FeatureCondition condition : rule.conditions()) {
                    conds.add(new RiskSnapshotPayload.Cond(condition.feature(),
                            condition.operator().name(), condition.expected()));
                }
                features.add(new RiskSnapshotPayload.Feature(rule.id(), rule.code(), scene.name(),
                        conds, rule.score(), rule.action().name(), rule.tags()));
            }
        });

        List<RiskSnapshotPayload.Ip> ips = new ArrayList<>();
        for (CompiledIpRule rule : snapshot.ipRules()) {
            ips.add(new RiskSnapshotPayload.Ip(rule.id(), rule.cidr(), rule.whitelist(), rule.action().name()));
        }

        List<RiskSnapshotPayload.Ban> bans = new ArrayList<>();
        snapshot.userBans().forEach((userId, ban) -> bans.add(new RiskSnapshotPayload.Ban(ban.userId(), ban.typeMask())));

        List<RiskSnapshotPayload.Profile> profiles = new ArrayList<>();
        addProfiles(profiles, "USER", snapshot.profiles().users());
        addProfiles(profiles, "DEVICE", snapshot.profiles().devices());
        addProfiles(profiles, "IP", snapshot.profiles().ips());
        addProfiles(profiles, "GROUP", snapshot.profiles().groups());

        List<RiskSnapshotPayload.Punishment> punishments = new ArrayList<>();
        snapshot.punishments().forEach((userId, values) -> {
            for (ActivePunishment punishment : values) {
                punishments.add(new RiskSnapshotPayload.Punishment(punishment.id(), userId,
                        punishment.sceneMask(), punishment.action().name(), punishment.tag()));
            }
        });

        return new RiskSnapshotPayload(snapshot.version(), snapshot.loadedAtEpochMillis(),
                rates, features, ips, bans, profiles, punishments);
    }

    private static void addProfiles(List<RiskSnapshotPayload.Profile> target, String type,
                                    Map<?, RiskProfile> source) {
        source.forEach((key, profile) -> target.add(
                new RiskSnapshotPayload.Profile(type, String.valueOf(key), profile.score(), profile.tags())));
    }
}
