package com.xy.lucky.connect.redis;

import com.xy.lucky.connect.config.LogConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * 在线注册表 {@code im:user:{userId}} 的读取与<b>比较并写入</b>（CAS）。
 *
 * <p><b>为什么用 CAS 取代分布式锁</b>：注册表的更新是「GET → 改 drivers → SET」的 read-modify-write，
 * 需要防止并发登录/断连互相覆盖（lost update）。{@link UserRouteLock} 用 per-user 分布式锁串行化这段 RMW，
 * 正确但昂贵——一次清理要 抢锁(SET NX) + GET + PTTL + SET/DEL + 放锁(EVAL) 共 <b>5 次 Redis 往返</b>，
 * 且同用户争用时抢锁还会自旋重试（最多 max-wait-ms/retry-interval-ms 次），实测十万级连接风暴下
 * 直接把清理队列打满（rejected=83000，退化为纯 TTL 兜底）。
 *
 * <p>CAS 把「校验旧值 + 保留 TTL 写回」压进<b>一个 Lua 脚本</b>，Redis 单线程执行天然原子，
 * 于是锁本身可以省掉：总往返降到 <b>GET + EVAL 共 2 次</b>，且没有自旋、没有锁 TTL 到期误放的窗口。
 * 冲突时（说明有并发写入，通常是同用户顶替登录）由调用方重读重算再试，语义与加锁等价。
 *
 * <p><b>TTL 语义</b>：脚本内用 {@code PTTL} 取剩余过期时间并原样写回，取不到有效 TTL（-1 无过期 / -2 无键）
 * 时回落到调用方给的默认值，杜绝把注册表写成永不过期的僵尸键——与加锁版本的兜底口径保持一致。
 */
@Slf4j(topic = LogConstant.Redis)
@Component
@RequiredArgsConstructor
public class UserRouteStore {

    /** 约定：newValue 传空串表示删除该键。 */
    public static final String DELETE = "";

    /** 返回 1 表示已应用；0 表示旧值不匹配（并发写入），调用方需重试。 */
    private static final DefaultRedisScript<Long> COMPARE_AND_SET = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if current == false then
              -- 键已消失：期望删除时视为幂等成功；期望写回则说明旧值已不在，交回调用方重算
              if ARGV[2] == '' then return 1 end
              return 0
            end
            if current ~= ARGV[1] then
              return 0
            end
            if ARGV[2] == '' then
              redis.call('DEL', KEYS[1])
              return 1
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl == nil or ttl <= 0 then
              ttl = tonumber(ARGV[3])
            end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ttl)
            return 1
            """, Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /** 读取注册表原始 JSON；键不存在返回 {@code null}。 */
    public String get(String routeKey) {
        return stringRedisTemplate.opsForValue().get(routeKey);
    }

    /**
     * 仅当当前值仍等于 {@code expected} 时写入 {@code newValue}（或删除），并保留原 TTL。
     *
     * @param newValue         新值；传 {@link #DELETE} 表示删除该键
     * @param defaultTtlMillis 原 TTL 不可用时的兜底过期时间
     * @return true = 已应用；false = 期间有并发写入，调用方应重读重算后再试
     */
    public boolean compareAndSet(String routeKey, String expected, String newValue, long defaultTtlMillis) {
        Long applied = stringRedisTemplate.execute(
                COMPARE_AND_SET,
                Collections.singletonList(routeKey),
                expected,
                newValue,
                Long.toString(Math.max(1L, defaultTtlMillis)));
        return applied != null && applied == 1L;
    }
}
