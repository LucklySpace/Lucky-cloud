package com.xy.lucky.message.sensitive;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.SensitiveWordProvider;
import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * 消息侧敏感词过滤器装配：两套词库、两个过滤器，共享一套白名单。
 * <ul>
 *   <li>{@code sensitiveWordFilter}（@Primary，替换库）：处置=替换(action_type=2) 的词。</li>
 *   <li>{@code blockSensitiveWordFilter}（拦截库）：处置=拦截(action_type=1) 的词，命中即拒发。</li>
 * </ul>
 * 两者均由 im-system 发布到各自 Redis 集合键；白名单(action_type=4)命中区间内的敏感词一律豁免（allow 优先于 deny）。
 * 定时刷新由 Starter 的调度器统一驱动（刷新容器内全部过滤器），并可被 im-system 广播即时唤醒。
 */
@Configuration
public class SensitiveWordFilterConfig {

    /** v2 结构化替换规则键。 */
    public static final String MASK_KEY = RedisKeys.Sensitive.RULES_MASK;
    /** v2 结构化拦截规则键。 */
    public static final String BLOCK_KEY = RedisKeys.Sensitive.RULES_BLOCK;
    public static final String LEGACY_MASK_KEY = RedisKeys.Sensitive.LEGACY_MASK;
    public static final String LEGACY_BLOCK_KEY = RedisKeys.Sensitive.LEGACY_BLOCK;
    /** 白名单库键；须与 im-system {@code SensitiveWordPublisher.WHITELIST_KEY} 一致。 */
    public static final String WHITELIST_KEY = RedisKeys.Sensitive.WHITELIST;

    @Bean
    @Primary
    public SensitiveWordFilter sensitiveWordFilter(SensitiveWordProperties properties,
                                                   StringRedisTemplate redis,
                                                   ObjectMapper objectMapper) {
        return new DfaSensitiveWordFilter(
                new RedisSetSensitiveWordProvider(redis, objectMapper, MASK_KEY, LEGACY_MASK_KEY),
                properties, whitelist(redis));
    }

    @Bean
    public BlockSensitiveWordFilter blockSensitiveWordFilter(SensitiveWordProperties properties,
                                                             StringRedisTemplate redis,
                                                             ObjectMapper objectMapper) {
        return new BlockSensitiveWordFilter(
                new RedisSetSensitiveWordProvider(redis, objectMapper, BLOCK_KEY, LEGACY_BLOCK_KEY),
                properties, whitelist(redis));
    }

    private static List<SensitiveWordProvider> whitelist(StringRedisTemplate redis) {
        return List.of(new RedisSetWordProvider(redis, WHITELIST_KEY));
    }
}
