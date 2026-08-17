package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import com.xy.lucky.auth.service.TokenVersionService;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.security.SecurityAuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 多端刷新回归：token meta 按 (userId, deviceId) 分槽，多设备并发登录各占各槽、互不覆盖。
 * <p>旧单槽实现（键 {@code im:auth:token:meta:{userId}}）下，后登录端会覆盖先登录端的 meta，
 * 先登录端 refresh 读到别人的 refresh token → 抛 AUTH_TOKEN_IS_INVALID。本用例对旧实现会失败。
 */
class AuthTokenServiceMultiDeviceTest {

    private Map<String, Object> store;
    private AuthTokenServiceImpl service;

    @BeforeEach
    void setUp() {
        store = new HashMap<>();
        RedisCache redisCache = mock(RedisCache.class);
        when(redisCache.set(anyString(), any(), anyLong(), any(TimeUnit.class)))
                .thenAnswer(inv -> {
                    store.put(inv.getArgument(0), inv.getArgument(1));
                    return true;
                });
        when(redisCache.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0)));
        when(redisCache.hasKey(anyString())).thenAnswer(inv -> store.containsKey(inv.getArgument(0)));

        SecurityAuthProperties props = new SecurityAuthProperties();
        props.setExpiration(30);
        props.setRefreshExpiration(720);
        props.setReuseRefreshTokens(Boolean.TRUE);

        TokenVersionService tokenVersionService = mock(TokenVersionService.class);
        when(tokenVersionService.getCurrentVersion(anyString())).thenReturn(0L);
        when(tokenVersionService.isVersionValid(anyString(), anyLong())).thenReturn(true);

        // 同步执行器：让 supplyAsync 的 JWT 签发与 best-effort 落库都内联跑（落库因 Dubbo 引用为 null 被吞，不影响）
        TaskExecutor sync = Runnable::run;
        // meta 存储默认 STRING_ONLY，只走旧 String 键（经同一 mock redisCache）；StringRedisTemplate 不被触及
        AuthTokenMetaStore metaStore = new AuthTokenMetaStore(mock(StringRedisTemplate.class), redisCache);
        service = new AuthTokenServiceImpl(redisCache, metaStore, props, tokenVersionService, sync);
    }

    @Test
    void concurrentDevicesKeepIndependentRefreshableSlots() {
        AuthTokenPair deviceA = service.issueTokens("1001", "deviceA", "1.1.1.1", null);
        AuthTokenPair deviceB = service.issueTokens("1001", "deviceB", "2.2.2.2", null);

        // 每端一个独立 meta 槽——旧单槽实现这里只有 1 个键（B 覆盖 A）
        long metaSlots = store.keySet().stream()
                .filter(key -> key.startsWith("im:auth:token:meta:1001:"))
                .count();
        assertThat(metaSlots).isEqualTo(2);

        // 两端各自都能用自己的 refresh token 刷新成功（旧实现先登录端 A 会抛 AUTH_TOKEN_IS_INVALID）
        AuthTokenPair refreshedA = service.refreshTokens(deviceA.getRefreshToken(), "1.1.1.1", "deviceA");
        assertThat(refreshedA.getAccessToken()).isNotBlank();

        AuthTokenPair refreshedB = service.refreshTokens(deviceB.getRefreshToken(), "2.2.2.2", "deviceB");
        assertThat(refreshedB.getAccessToken()).isNotBlank();
    }
}
