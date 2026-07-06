package com.xy.lucky.message.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 会话消息序号：Redis Lua 原子「按需初始化 + INCR」，替代 hasKey + 分布式锁 + 自旋等待。
 */
@Component
@RequiredArgsConstructor
public class SessionSequenceRedis {

    /**
     * 表示 key 不存在且需在 Java 侧加载 DB 最大序号后再重试。
     */
    static final String NEED_BASELINE = "-1";

    private static final DefaultRedisScript<Long> INIT_AND_INCR = new DefaultRedisScript<>(
            """
                    local key = KEYS[1]
                    local baseline = ARGV[1]
                    local current = redis.call('GET', key)
                    if current == false then
                      if baseline == '-1' then
                        return -1
                      end
                      redis.call('SET', key, baseline)
                      return redis.call('INCR', key)
                    end
                    if tonumber(current) == nil then
                      if baseline == '-1' then
                        return -1
                      end
                      redis.call('SET', key, baseline)
                    end
                    return redis.call('INCR', key)
                    """,
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * @param sequenceKey 序号 Redis key
     * @param baseline    已持久化的最大序号；key 冷启动时传 {@code null} 由调用方加载后再重试
     * @return 新序号；{@code -1} 表示需先加载 baseline
     */
    public long increment(String sequenceKey, Long baseline) {
        String baselineArg = baseline == null ? NEED_BASELINE : String.valueOf(baseline);
        Long result = stringRedisTemplate.execute(INIT_AND_INCR, List.of(sequenceKey), baselineArg);
        if (result == null) {
            throw new IllegalStateException("session sequence script returned null, key=" + sequenceKey);
        }
        return result;
    }
}
