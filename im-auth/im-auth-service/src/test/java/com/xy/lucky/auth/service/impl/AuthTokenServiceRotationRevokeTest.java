package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import com.xy.lucky.auth.service.TokenVersionService;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.core.utils.AuthTokenKeys;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.SecurityAuthProperties;
import com.xy.lucky.security.exception.AuthenticationFailException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 刷新令牌轮换一次性（SET NX 原子认领）+ 登出撤销只拉黑验签通过的令牌且 TTL 封顶。
 * 内存 Map 模拟 Redis：{@code set} 覆盖写、{@code setIfAbsent} 用 putIfAbsent 保证原子语义、记录每个键的 TTL。
 */
class AuthTokenServiceRotationRevokeTest {

    private static final int ACCESS_TTL_MIN = 30;
    private static final int REFRESH_TTL_HOURS = 720;

    private Map<String, Object> store;
    private Map<String, Long> ttlSeconds;
    private AuthTokenServiceImpl service;

    @BeforeEach
    void setUp() {
        store = new ConcurrentHashMap<>();
        ttlSeconds = new ConcurrentHashMap<>();
        RedisCache redisCache = mock(RedisCache.class);
        when(redisCache.set(anyString(), any(), anyLong(), any(TimeUnit.class))).thenAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            ttlSeconds.put(inv.getArgument(0), inv.getArgument(2));
            return true;
        });
        when(redisCache.setIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class))).thenAnswer(inv -> {
            boolean claimed = store.putIfAbsent(inv.getArgument(0), inv.getArgument(1)) == null;
            if (claimed) {
                ttlSeconds.put(inv.getArgument(0), inv.getArgument(2));
            }
            return claimed;
        });
        when(redisCache.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0)));
        when(redisCache.hasKey(anyString())).thenAnswer(inv -> store.containsKey(inv.getArgument(0)));

        SecurityAuthProperties props = new SecurityAuthProperties();
        props.setExpiration(ACCESS_TTL_MIN);
        props.setRefreshExpiration(REFRESH_TTL_HOURS);
        // 轮换语义：刷新签发新对、旧 refresh 作废
        props.setReuseRefreshTokens(Boolean.FALSE);

        TokenVersionService tokenVersionService = mock(TokenVersionService.class);
        when(tokenVersionService.getCurrentVersion(anyString())).thenReturn(0L);
        when(tokenVersionService.isVersionValid(anyString(), anyLong())).thenReturn(true);

        TaskExecutor sync = Runnable::run;
        AuthTokenMetaStore metaStore = new AuthTokenMetaStore(mock(StringRedisTemplate.class), redisCache);
        service = new AuthTokenServiceImpl(redisCache, metaStore, props, tokenVersionService, sync);
    }

    // ==================== 刷新一次性 ====================

    /** 同一 refresh 二次刷新：第一次成功、第二次按重放拒绝（AUTH_TOKEN_IS_INVALID），旧 refresh 已入黑名单。 */
    @Test
    void secondRefreshWithSameTokenIsRejected() {
        AuthTokenPair issued = service.issueTokens("1001", "devA", "1.1.1.1", null);
        String oldRefresh = issued.getRefreshToken();

        AuthTokenPair rotated = service.refreshTokens(oldRefresh, "1.1.1.1", "devA");
        assertThat(rotated.getRefreshToken()).isNotEqualTo(oldRefresh);
        assertThat(store).containsKey(AuthTokenKeys.blacklistKey(oldRefresh));

        assertThatThrownBy(() -> service.refreshTokens(oldRefresh, "1.1.1.1", "devA"))
                .isInstanceOf(AuthenticationFailException.class)
                .extracting(e -> ((AuthenticationFailException) e).getResultCode())
                .isEqualTo(ResultCode.AUTH_TOKEN_IS_INVALID);
        // 新 refresh 正常可用
        assertThat(service.refreshTokens(rotated.getRefreshToken(), "1.1.1.1", "devA").getAccessToken()).isNotBlank();
    }

    /** 并发用同一 refresh 刷新：SET NX 认领保证恰好一个成功，其余全部拒绝。 */
    @Test
    void concurrentRefreshWithSameTokenSucceedsExactlyOnce() throws Exception {
        String refresh = service.issueTokens("1001", "devA", "1.1.1.1", null).getRefreshToken();
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        service.refreshTokens(refresh, "1.1.1.1", "devA");
                        success.incrementAndGet();
                    } catch (AuthenticationFailException e) {
                        rejected.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(success.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(threads - 1);
    }

    // ==================== 登出撤销 ====================

    /** 垃圾串 / 篡改签名的令牌不入黑名单（否则匿名请求可无限往 Redis 灌键）。 */
    @Test
    void revokeIgnoresUnverifiableTokens() {
        String forged = JwtUtil.createAccessToken("1001", 0, 10, ChronoUnit.MINUTES) + "x";
        service.revokeTokens("not-a-jwt", forged);
        assertThat(store).isEmpty();
    }

    /** 令牌类型放错槽位（refresh 当 access 传）也不拉黑：否则会以 access 的短 TTL 封顶，refresh 提前"解封"。 */
    @Test
    void revokeRejectsTokenUseMismatch() {
        String refresh = JwtUtil.createRefreshToken("1001", 0, 1, ChronoUnit.HOURS);
        service.revokeTokens(refresh, null);
        assertThat(store).isEmpty();
    }

    /** 合法令牌拉黑：TTL = min(剩余, 对应类型配置上限)。 */
    @Test
    void revokeBlacklistsVerifiedTokensWithCappedTtl() {
        // 剩余远小于上限 → 取剩余
        String shortAccess = JwtUtil.createAccessToken("1001", 0, 5, ChronoUnit.MINUTES);
        // 剩余远大于配置上限（refresh 上限 720h）→ 取上限
        String longRefresh = JwtUtil.createRefreshToken("1001", 0, 100000, ChronoUnit.HOURS);

        service.revokeTokens(shortAccess, longRefresh);

        long accessTtl = ttlSeconds.get(AuthTokenKeys.blacklistKey(shortAccess));
        assertThat(accessTtl).isBetween(1L, TimeUnit.MINUTES.toSeconds(5));
        long refreshTtl = ttlSeconds.get(AuthTokenKeys.blacklistKey(longRefresh));
        assertThat(refreshTtl).isEqualTo(TimeUnit.HOURS.toSeconds(REFRESH_TTL_HOURS));
        // 拉黑后 access 校验立即失效
        assertThat(service.isAccessTokenValid(shortAccess)).isFalse();
    }
}
