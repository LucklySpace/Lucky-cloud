package com.xy.lucky.message.routing;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * HRW-first 影子对账:并行计算 HRW 预测的首选 broker 并与 Redis 权威路由({@code allBrokerIds()})比对，
 * <b>只打点、绝不改变投递</b>。灰度切快路径前用它量化命中率与失配构成，决定是否达标。
 *
 * <h3>为什么必须先影子</h3>
 * 快路径的正确性取决于「预测节点 == 用户实际所在节点」的稳态命中率，以及失配时能否安全回退。影子期在
 * 真实流量上测得的分类分布，是切换与否的唯一依据(见任务:先并行对账达标再切)。
 *
 * <h3>分类口径</h3>
 * <ul>
 *   <li>{@code hit_single} —— 用户在线且只在一个 broker，预测命中:快路径可直投、零 Redis 读(理想稳态)。</li>
 *   <li>{@code hit_multi} —— 用户多端在线于多个 broker，预测命中其一:快路径达该节点全部设备；其余节点上的
 *       同账号设备为「多端分裂」残留，需 sequence/离线补齐。此计数即分裂率。</li>
 *   <li>{@code miss_elsewhere} —— 用户在线但预测 broker 不在其实际所在集合:快路径会投到「活着但没有该用户」
 *       的节点 → 依赖连接侧 route-miss 回退(Phase 2)。此计数即失配率。</li>
 *   <li>{@code no_prediction} —— 用户在线但快照无可用节点(启动未就绪/发现为空):快路径无从预测，退权威路由。</li>
 *   <li>{@code predicted_online_but_offline} —— 用户实际离线但 HRW 给出节点:快路径会误投活节点 →
 *       route-miss → 转离线兜底。</li>
 *   <li>{@code offline_agreed} —— 双方都判离线:一致。</li>
 * </ul>
 *
 * <p>命中率 ≈ {@code (hit_single + hit_multi) / (在线样本)}。仅当 {@code shadow-enabled=true} 装配。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "lucky.im.message.routing.hrw", name = "shadow-enabled", havingValue = "true")
public class HrwShadowComparator {

    /** 失配日志采样:每 N 次失配打一条，避免海量流量下日志洪流。 */
    private static final long MISMATCH_LOG_SAMPLE = 500L;

    enum Outcome {
        HIT_SINGLE, HIT_MULTI, MISS_ELSEWHERE, NO_PREDICTION, PREDICTED_ONLINE_BUT_OFFLINE, OFFLINE_AGREED
    }

    private final ConnectNodeRegistry registry;
    private final EnumMap<Outcome, Counter> counters = new EnumMap<>(Outcome.class);
    private final AtomicLong mismatchSeq = new AtomicLong();

    public HrwShadowComparator(ConnectNodeRegistry registry, MeterRegistry meterRegistry) {
        this.registry = registry;
        for (Outcome outcome : Outcome.values()) {
            counters.put(outcome, Counter.builder("im_message_hrw_shadow_total")
                    .description("HRW-first shadow compare: predicted broker vs authoritative Redis route")
                    .tag("outcome", outcome.name().toLowerCase(Locale.ROOT))
                    .register(meterRegistry));
        }
    }

    /**
     * 记录一个用户的对账结果。<b>纯打点、幂等、绝不抛异常</b>——任何失败都不得影响投递。
     *
     * @param userId              目标用户
     * @param authoritativeBrokers 该用户 Redis 权威路由的全部 broker(离线为空)
     */
    public void record(String userId, Set<String> authoritativeBrokers) {
        try {
            String predicted = registry.preferredBrokerId(userId);
            Outcome outcome = classify(predicted, authoritativeBrokers);
            counters.get(outcome).increment();
            if (isMismatch(outcome) && mismatchSeq.incrementAndGet() % MISMATCH_LOG_SAMPLE == 0) {
                log.info("HRW 影子失配采样: event=hrw.shadow action=compare outcome={} userId={} predicted={} authoritative={} snapshotSize={}",
                        outcome.name().toLowerCase(Locale.ROOT), userId, predicted,
                        authoritativeBrokers, registry.snapshotSize());
            }
        } catch (Exception e) {
            // 对账绝不能影响投递:吞掉并仅告警一次性 debug
            if (log.isDebugEnabled()) {
                log.debug("HRW 影子对账异常(忽略): reason={}", e.getMessage());
            }
        }
    }

    /** 纯分类(可单测):不依赖任何外部状态。 */
    static Outcome classify(String predicted, Set<String> authoritativeBrokers) {
        boolean online = authoritativeBrokers != null && !authoritativeBrokers.isEmpty();
        if (!online) {
            return predicted == null ? Outcome.OFFLINE_AGREED : Outcome.PREDICTED_ONLINE_BUT_OFFLINE;
        }
        if (predicted == null) {
            return Outcome.NO_PREDICTION;
        }
        if (!authoritativeBrokers.contains(predicted)) {
            return Outcome.MISS_ELSEWHERE;
        }
        return authoritativeBrokers.size() == 1 ? Outcome.HIT_SINGLE : Outcome.HIT_MULTI;
    }

    private static boolean isMismatch(Outcome outcome) {
        return outcome == Outcome.MISS_ELSEWHERE || outcome == Outcome.PREDICTED_ONLINE_BUT_OFFLINE;
    }
}
