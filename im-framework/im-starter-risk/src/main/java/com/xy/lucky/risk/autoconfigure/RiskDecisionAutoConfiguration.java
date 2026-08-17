package com.xy.lucky.risk.autoconfigure;

import com.xy.lucky.risk.config.RiskProperties;
import com.xy.lucky.risk.decider.RedisRiskAuditPublisher;
import com.xy.lucky.risk.decider.RedisRiskSnapshotSource;
import com.xy.lucky.risk.engine.RedisRiskCounter;
import com.xy.lucky.risk.engine.RiskCounter;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.risk.engine.RiskDecisionListener;
import com.xy.lucky.risk.engine.RiskEngine;
import com.xy.lucky.risk.engine.RiskSnapshotSource;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * 风控决策 SDK 自动装配：在具备 Redis 的业务模块内，装配「本地读快照 + 本地计数评估」的 {@link RiskDecider}，
 * 使热路径决策零 Dubbo RPC。快照来源与决策监听均可被容器内同类型 Bean 覆盖（如 im-risk 服务用本地 DB 快照）。
 * <p>{@code lucky.im.risk.enabled=false} 时本配置整体跳过，由 {@link RiskDecisionDisabledAutoConfiguration}
 * 注册恒放行的 {@code NoopRiskDecider}，保证业务闸门注入 {@link RiskDecider} 不会 NoSuchBean。
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(RiskProperties.class)
@ConditionalOnClass(StringRedisTemplate.class)
@ConditionalOnProperty(prefix = "lucky.im.risk", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RiskDecisionAutoConfiguration {

    /** 兜底指标注册表：模块未接入 Micrometer 时也能装配决策器（有 actuator 的模块会跳过本兜底）。 */
    @Bean
    @ConditionalOnMissingBean(MeterRegistry.class)
    public MeterRegistry riskMeterRegistry() {
        return new SimpleMeterRegistry();
    }

    @Bean
    @ConditionalOnMissingBean(RiskCounter.class)
    public RiskCounter riskCounter(StringRedisTemplate redisTemplate) {
        return new RedisRiskCounter(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(RiskSnapshotSource.class)
    public RedisRiskSnapshotSource riskSnapshotSource(StringRedisTemplate redisTemplate) {
        RedisRiskSnapshotSource source = new RedisRiskSnapshotSource(redisTemplate);
        source.refresh();
        return source;
    }

    @Bean
    @ConditionalOnMissingBean(RiskDecisionListener.class)
    public RiskDecisionListener riskDecisionListener(StringRedisTemplate redisTemplate, RiskProperties properties) {
        return new RedisRiskAuditPublisher(redisTemplate, properties);
    }

    @Bean
    @ConditionalOnMissingBean(RiskDecider.class)
    public RiskEngine riskDecider(RiskSnapshotSource snapshotSource, RiskCounter counter,
                                  RiskDecisionListener listener, RiskProperties properties,
                                  MeterRegistry meterRegistry) {
        return new RiskEngine(snapshotSource, counter, listener, properties, meterRegistry);
    }

    /** 仅当快照来源为默认的 Redis 实现时才需要定时刷新；被本地 DB 快照覆盖的场景（im-risk）无需本调度。 */
    @Bean(destroyMethod = "shutdownNow")
    @ConditionalOnMissingBean(name = "riskSnapshotRefreshScheduler")
    public ScheduledExecutorService riskSnapshotRefreshScheduler(RiskSnapshotSource snapshotSource,
                                                                 RiskProperties properties) {
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "risk-snapshot-refresh");
            thread.setDaemon(true);
            return thread;
        };
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(threadFactory);
        if (snapshotSource instanceof RedisRiskSnapshotSource redisSource) {
            long intervalMs = Math.max(1_000L, properties.snapshotRefreshInterval().toMillis());
            scheduler.scheduleWithFixedDelay(redisSource::refresh, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
            log.info("风控快照本地刷新已开启: 间隔={}ms", intervalMs);
        }
        return scheduler;
    }
}
