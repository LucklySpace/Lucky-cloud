package com.xy.lucky.message.user;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.exception.MessageException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 用户状态拦截：按 im-system 发布到 Redis 的「禁用用户集合」，在发送时拦截封禁账号。
 * <p>
 * 键 {@code im:user:disabled}（Set）由 im-system 管理端维护；被禁用是稀疏集合。
 * 高并发优化：本地缓存整份集合（volatile Set + AtomicLong CAS 抢占刷新，每 10s 一次 SMEMBERS，零锁），
 * 命中即本地 {@code Set.contains}、**零 Redis 逐条查询**；尚未加载(null)时回退单键 SISMEMBER，保证不漏判。
 * Redis 读失败放行（可用性优先）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserStateGuard {

    /** 与 im-system UserStatusPublisher 约定一致。 */
    private static final String DISABLED_KEY = RedisKeys.User.DISABLED;
    /** 本地快照刷新间隔（ms）；禁用变更的可见延迟上限。 */
    private static final long REFRESH_TTL_MS = 10_000L;

    private final StringRedisTemplate stringRedisTemplate;

    private volatile Set<String> disabled = null; // null=尚未加载
    private final AtomicLong refreshAt = new AtomicLong(0);

    /** 发送方被禁用则拒发。 */
    public void assertActive(String userId) {
        if (!StringUtils.hasText(userId)) {
            return;
        }
        if (isDisabled(userId)) {
            throw new MessageException(ResultCode.USER_DISABLED, "账号已被禁用，无法发送消息");
        }
    }

    private boolean isDisabled(String userId) {
        Set<String> snap = snapshot();
        if (snap != null) {
            return snap.contains(userId);
        }
        // 首次快照未就绪：回退单键判断，避免加载前放水
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.opsForSet().isMember(DISABLED_KEY, userId));
        } catch (Exception e) {
            log.warn("读取用户禁用集合失败，放行: userId={}, err={}", userId, e.getMessage());
            return false;
        }
    }

    private Set<String> snapshot() {
        long now = System.currentTimeMillis();
        long due = refreshAt.get();
        if (now >= due && refreshAt.compareAndSet(due, now + REFRESH_TTL_MS)) {
            try {
                Set<String> members = stringRedisTemplate.opsForSet().members(DISABLED_KEY);
                disabled = members == null ? Set.of() : Set.copyOf(members);
            } catch (Exception e) {
                log.warn("刷新用户禁用集合失败，沿用旧快照: {}", e.getMessage());
            }
        }
        return disabled;
    }
}
