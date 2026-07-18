package com.xy.lucky.message.sensitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 消息侧敏感词过滤器装配：两套词库、两个过滤器。
 * <ul>
 *   <li>{@code sensitiveWordFilter}（@Primary，替换库）：处置=替换(action_type=2) 的词。</li>
 *   <li>{@code blockSensitiveWordFilter}（拦截库）：处置=拦截(action_type=1) 的词，命中即拒发。</li>
 * </ul>
 * 两者均由 im-system 发布到各自 Redis 集合键；定时刷新由 Starter 的调度器统一驱动（刷新容器内全部过滤器）。
 */
@Configuration
public class SensitiveWordFilterConfig {

    /** v2 结构化替换规则键。 */
    public static final String MASK_KEY = "im:sensitive:rules:mask";
    /** v2 结构化拦截规则键。 */
    public static final String BLOCK_KEY = "im:sensitive:rules:block";
    public static final String LEGACY_MASK_KEY = "im:sensitive:words";
    public static final String LEGACY_BLOCK_KEY = "im:sensitive:words:block";

    @Bean
    @Primary
    public SensitiveWordFilter sensitiveWordFilter(SensitiveWordProperties properties,
                                                   StringRedisTemplate redis,
                                                   ObjectMapper objectMapper) {
        return new DfaSensitiveWordFilter(
                new RedisSetSensitiveWordProvider(redis, objectMapper, MASK_KEY, LEGACY_MASK_KEY), properties);
    }

    @Bean
    public BlockSensitiveWordFilter blockSensitiveWordFilter(SensitiveWordProperties properties,
                                                             StringRedisTemplate redis,
                                                             ObjectMapper objectMapper) {
        return new BlockSensitiveWordFilter(
                new RedisSetSensitiveWordProvider(redis, objectMapper, BLOCK_KEY, LEGACY_BLOCK_KEY), properties);
    }
}
