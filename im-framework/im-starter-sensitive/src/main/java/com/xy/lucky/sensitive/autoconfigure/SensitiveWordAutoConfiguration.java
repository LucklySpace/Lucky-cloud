package com.xy.lucky.sensitive.autoconfigure;

import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.SensitiveWordProvider;
import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * 敏感词过滤自动装配。
 * <p>
 * 装配 {@link SensitiveWordFilter}（DFA 实现，聚合容器内全部 {@link SensitiveWordProvider}）。
 * 无词源时词库为空、过滤为安全空操作。{@code refreshInterval > 0} 时后台定时刷新词库。
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(SensitiveWordProperties.class)
@ConditionalOnProperty(prefix = "lucky.im.sensitive", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SensitiveWordAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SensitiveWordFilter.class)
    public SensitiveWordFilter sensitiveWordFilter(ObjectProvider<SensitiveWordProvider> providers,
                                                   SensitiveWordProperties properties) {
        List<SensitiveWordProvider> list = providers.orderedStream().toList();
        return new DfaSensitiveWordFilter(list, properties);
    }

    /**
     * 定时刷新调度器：独立单线程守护调度，不依赖 {@code @EnableScheduling}；容器关闭时释放。
     */
    @Bean(destroyMethod = "shutdownNow")
    @ConditionalOnProperty(prefix = "lucky.im.sensitive", name = "refresh-interval", matchIfMissing = true)
    public ScheduledExecutorService sensitiveWordRefreshScheduler(ObjectProvider<SensitiveWordFilter> filters,
                                                                  SensitiveWordProperties properties) {
        long intervalMs = properties.getRefreshInterval() == null ? 0L : properties.getRefreshInterval().toMillis();
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "sensitive-word-refresh");
            thread.setDaemon(true);
            return thread;
        };
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(threadFactory);
        if (intervalMs > 0) {
            // 刷新容器内全部过滤器（支持多词库：如脱敏库 + 拦截库）
            scheduler.scheduleWithFixedDelay(() -> filters.forEach(SensitiveWordFilter::refresh),
                    intervalMs, intervalMs, TimeUnit.MILLISECONDS);
            log.info("敏感词库定时刷新已开启: 间隔={}ms", intervalMs);
        }
        return scheduler;
    }
}
