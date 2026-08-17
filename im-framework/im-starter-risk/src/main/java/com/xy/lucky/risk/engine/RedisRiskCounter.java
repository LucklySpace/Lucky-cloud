package com.xy.lucky.risk.engine;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.ArrayList;
import java.util.List;

public class RedisRiskCounter implements RiskCounter {

    private static final String EVENT_KEY_PREFIX = "im:risk:event:";
    private static final DefaultRedisScript<List> INCREMENT_SCRIPT = new DefaultRedisScript<>("""
            local counts = {}
            local duplicate = redis.call('EXISTS', KEYS[1]) == 1
            if not duplicate then
                redis.call('PSETEX', KEYS[1], ARGV[1], '1')
            end
            for index = 2, #KEYS do
                local key = KEYS[index]
                local argumentIndex = index
                if duplicate then
                    counts[index - 1] = tonumber(redis.call('GET', key) or '0')
                else
                local current = redis.call('INCR', key)
                if current == 1 then
                        redis.call('PEXPIRE', key, ARGV[argumentIndex])
                    end
                    counts[index - 1] = current
                end
            end
            return counts
            """, List.class);

    private final StringRedisTemplate redisTemplate;

    public RedisRiskCounter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    @SuppressWarnings("unchecked")
    public long[] incrementOnce(String eventId, List<String> keys, int[] windowSeconds) {
        if (keys.isEmpty()) {
            return new long[0];
        }
        List<String> redisKeys = new ArrayList<>(keys.size() + 1);
        redisKeys.add(EVENT_KEY_PREFIX + eventId);
        redisKeys.addAll(keys);
        List<String> arguments = new ArrayList<>(windowSeconds.length + 1);
        long markerTtlMillis = 0;
        for (int windowSecond : windowSeconds) {
            markerTtlMillis = Math.max(markerTtlMillis, windowSecond * 1_000L);
        }
        arguments.add(Long.toString(markerTtlMillis));
        for (int windowSecond : windowSeconds) {
            arguments.add(Long.toString(windowSecond * 1_000L));
        }
        List<Long> counts = redisTemplate.execute(INCREMENT_SCRIPT, redisKeys, arguments.toArray());
        if (counts == null || counts.size() != keys.size()) {
            throw new IllegalStateException("Redis 风控批量计数结果不完整");
        }
        long[] result = new long[counts.size()];
        for (int index = 0; index < counts.size(); index++) {
            result[index] = counts.get(index);
        }
        return result;
    }
}
