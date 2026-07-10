package com.xy.lucky.auth.security.helper;

import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.database.user.ImUserDubboService;
import com.xy.lucky.security.exception.AuthenticationFailException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录态用户信息本地缓存助手
 *
 * <p>在高频登录场景（如短时间内大量用户登录）下，通过短期本地缓存减少对用户服务的同步 RPC 调用。
 * 同时维护 userId → 用户 和 mobile → 用户 两张索引，支持两种查询路径。
 *
 * <p>缓存时长通过配置项 {@code auth.user-cache-seconds} 控制（默认 30 秒）。
 * 密码修改时需主动调用 {@link #evictByUserId} 清除缓存，防止旧密码仍可登录。
 */
@Slf4j
@Component
public class AuthUserCacheHelper {

    @DubboReference
    private ImUserDubboService imUserDubboService;

    @Value("${auth.user-cache-seconds:30}")
    private long cacheSeconds;

    private long ttlMs;

    private final ConcurrentHashMap<Long, CachedUser> userIdIndex = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CachedUser> mobileIndex = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        ttlMs = Math.max(1L, cacheSeconds) * 1000L;
    }

    /**
     * 按用户 ID 加载快照，不存在或 ID 无效时抛出 {@link ResultCode#ACCOUNT_NOT_FOUND}
     */
    public AuthUserSnapshot requirePresentByUserId(String userId) {
        AuthUserSnapshot user = requireByUserId(userId);
        if (user == null) {
            log.warn("用户不存在: userId={}", userId);
            throw new AuthenticationFailException(ResultCode.AUTH_ACCOUNT_NOT_FOUND);
        }
        return user;
    }

    /**
     * 按用户 ID 查询用户快照（优先命中本地缓存，过期则透传 RPC）
     *
     * @param userId 用户 ID
     * @return 用户快照，不存在时返回 null
     */
    public AuthUserSnapshot requireByUserId(String userId) {
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        final long uid;
        try {
            uid = Long.parseLong(userId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
        long now = System.currentTimeMillis();
        CachedUser cached = userIdIndex.get(uid);
        if (cached != null && cached.expireAtMs > now) {
            return cached.snapshot;
        }

        ImUserPo user = imUserDubboService.queryOne(uid);
        if (user == null) {
            userIdIndex.remove(uid);
            return null;
        }
        AuthUserSnapshot snapshot = AuthUserSnapshot.from(user);
        putCache(snapshot, now);
        return snapshot;
    }

    /**
     * 按手机号加载快照，不存在时抛出 {@link ResultCode#ACCOUNT_NOT_FOUND}
     */
    public AuthUserSnapshot requirePresentByMobile(String mobile) {
        AuthUserSnapshot user = requireByMobile(mobile);
        if (user == null) {
            log.warn("用户不存在: phone={}", mobile);
            throw new AuthenticationFailException(ResultCode.AUTH_ACCOUNT_NOT_FOUND);
        }
        return user;
    }

    /**
     * 按手机号查询用户快照（优先命中本地缓存，过期则透传 RPC）
     *
     * @param mobile 手机号
     * @return 用户快照，不存在时返回 null
     */
    public AuthUserSnapshot requireByMobile(String mobile) {
        if (!StringUtils.hasText(mobile)) {
            return null;
        }
        String key = mobile.trim();
        long now = System.currentTimeMillis();
        CachedUser cached = mobileIndex.get(key);
        if (cached != null && cached.expireAtMs > now) {
            return cached.snapshot;
        }

        ImUserPo user = imUserDubboService.queryOneByMobile(key);
        if (user == null) {
            mobileIndex.remove(key);
            return null;
        }
        AuthUserSnapshot snapshot = AuthUserSnapshot.from(user);
        putCache(snapshot, now);
        return snapshot;
    }

    /**
     * 主动驱逐指定用户的缓存（密码修改、账号状态变更时调用）
     *
     * @param userId 用户 ID
     */
    public void evictByUserId(String userId) {
        if (!StringUtils.hasText(userId)) {
            return;
        }
        final long uid;
        try {
            uid = Long.parseLong(userId.trim());
        } catch (NumberFormatException e) {
            return;
        }
        CachedUser removed = userIdIndex.remove(uid);
        if (removed != null && StringUtils.hasText(removed.snapshot.mobile())) {
            mobileIndex.remove(removed.snapshot.mobile());
        }
    }

    private void putCache(AuthUserSnapshot snapshot, long now) {
        CachedUser entry = new CachedUser(snapshot, now + ttlMs);
        userIdIndex.put(snapshot.userId(), entry);
        if (StringUtils.hasText(snapshot.mobile())) {
            mobileIndex.put(snapshot.mobile(), entry);
        }
    }

    /**
     * 缓存条目（不可变，天然线程安全）
     */
    private record CachedUser(AuthUserSnapshot snapshot, long expireAtMs) {
    }

    /**
     * 用户信息快照，仅包含认证所需的最小字段，避免持有完整 PO 对象
     *
     * @param userId   用户 ID
     * @param password 编码后的密码
     * @param mobile   手机号
     */
    public record AuthUserSnapshot(Long userId, String password, String mobile) {

        /**
         * 从持久化对象构建快照
         *
         * @param user 用户 PO
         * @return 用户快照
         */
        static AuthUserSnapshot from(ImUserPo user) {
            return new AuthUserSnapshot(user.getUserId(), user.getPassword(), user.getMobile());
        }
    }
}
