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

    /**
     * 原子「按需初始化 + INCRBY step」，一次预留一段连续序号块，返回块<b>上界（含）</b>。
     * 块区间为 {@code [ret-step+1, ret]}，全部归调用者独占；下次调用的块严格更高，故不同预留天然互斥。
     */
    private static final DefaultRedisScript<Long> INIT_AND_INCRBY = new DefaultRedisScript<>(
            """
                    local key = KEYS[1]
                    local baseline = ARGV[1]
                    local step = tonumber(ARGV[2])
                    local current = redis.call('GET', key)
                    if current == false or tonumber(current) == nil then
                      if baseline == '-1' then
                        return -1
                      end
                      redis.call('SET', key, baseline)
                    end
                    return redis.call('INCRBY', key, step)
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

    /**
     * 原子预留一段 {@code step} 长的序号块，返回块上界（含）。块区间 {@code [ret-step+1, ret]} 归调用者独占。
     * 用于序号本地化：一次 Redis 往返摊薄 step 条消息的发号成本，Redis 计数器即持久高水位（rebalance 安全）。
     *
     * @param sequenceKey 序号 Redis key
     * @param baseline    冷启动 baseline（key 不存在时的起点，通常为 DB 最大序号）；传 {@code null} 表示需先加载
     * @param step        块长（>=1）
     * @return 块上界（含）；{@code -1} 表示 key 冷启动且未提供 baseline，需加载后重试
     */
    public long reserveBlock(String sequenceKey, Long baseline, int step) {
        String baselineArg = baseline == null ? NEED_BASELINE : String.valueOf(baseline);
        Long result = stringRedisTemplate.execute(
                INIT_AND_INCRBY, List.of(sequenceKey), baselineArg, String.valueOf(Math.max(1, step)));
        if (result == null) {
            throw new IllegalStateException("session sequence block script returned null, key=" + sequenceKey);
        }
        return result;
    }
}
