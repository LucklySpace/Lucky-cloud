package com.xy.lucky.connect.netty.process.impl;

import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import com.xy.lucky.core.utils.JwtUtil;
import org.junit.jupiter.api.Test;

import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class HeartBeatProcessTest {

    private final HeartBeatProcess process = new HeartBeatProcess(mock(RouteHeartbeatBatcher.class));

    @Test
    void farFromExpiryUsesCachedTimestampWithoutParsingToken() {
        ConnectionHeartbeatState state = new ConnectionHeartbeatState(new byte[]{1},
                System.currentTimeMillis() + 60 * 60_000L);
        // 非法 token 若被解析会判定需要刷新；false 证明走的是 long 比较快路径。
        assertFalse(process.tokenNeedsRefresh(state, "not-a-jwt", 3));
    }

    @Test
    void refreshedTokenReplacesNearExpiryCache() {
        ConnectionHeartbeatState state = new ConnectionHeartbeatState(new byte[]{1},
                System.currentTimeMillis() + 30_000L);
        String refreshedToken = JwtUtil.createToken("u1", 1L, 1L, ChronoUnit.HOURS);

        assertFalse(process.tokenNeedsRefresh(state, refreshedToken, 3));
        assertTrue(state.tokenExpiresAtMillis() > System.currentTimeMillis() + 50 * 60_000L);
    }

    // ==================== 心跳验签缓存（同 token 跳过全量验签，零安全降级） ====================

    @Test
    void sameTokenWithinWindowSkipsRevalidation() {
        ConnectionHeartbeatState state = new ConnectionHeartbeatState(new byte[]{1}, 0L);
        String token = JwtUtil.createToken("u1", 1L, 1L, ChronoUnit.HOURS);
        long t0 = System.currentTimeMillis();

        // 首次：全量验签并登记可信缓存，时间戳记为 t0
        assertEquals("u1", process.trustedUserIdOrValidate(state, token, t0));
        assertEquals(t0, state.lastFullValidationAtMillis());

        // 同 token、窗口内(+30s)、未过期(1h) → 走缓存：返回同 userId 且不再全量验签(时间戳不变)
        assertEquals("u1", process.trustedUserIdOrValidate(state, token, t0 + 30_000L));
        assertEquals(t0, state.lastFullValidationAtMillis());
    }

    @Test
    void changedTokenTriggersRevalidation() {
        ConnectionHeartbeatState state = new ConnectionHeartbeatState(new byte[]{1}, 0L);
        String tokenA = JwtUtil.createToken("u1", 1L, 1L, ChronoUnit.HOURS);
        String tokenB = JwtUtil.createToken("u2", 1L, 1L, ChronoUnit.HOURS);
        long t0 = System.currentTimeMillis();

        assertEquals("u1", process.trustedUserIdOrValidate(state, tokenA, t0));
        // 换 token（不同指纹）→ 重新全量验签：返回新 userId 且刷新时间戳
        long t1 = t0 + 1_000L;
        assertEquals("u2", process.trustedUserIdOrValidate(state, tokenB, t1));
        assertEquals(t1, state.lastFullValidationAtMillis());
    }

    @Test
    void staleCachedExpiryForcesRevalidation() {
        ConnectionHeartbeatState state = new ConnectionHeartbeatState(new byte[]{1}, 0L);
        String token = JwtUtil.createToken("u1", 1L, 1L, ChronoUnit.HOURS);
        long t0 = System.currentTimeMillis();
        process.trustedUserIdOrValidate(state, token, t0);

        // 人为把缓存过期时间改到过去：模拟窗口内 token 已过期
        state.tokenExpiresAtMillis(t0 - 1_000L);
        long t1 = t0 + 30_000L; // 仍在 60s 窗口内
        // 缓存过期时间已过 → 不走缓存 → 重新全量验签(token 本身有效) → 返回 u1 且刷新时间戳
        assertEquals("u1", process.trustedUserIdOrValidate(state, token, t1));
        assertEquals(t1, state.lastFullValidationAtMillis());
    }

    @Test
    void invalidTokenReturnsNull() {
        ConnectionHeartbeatState state = new ConnectionHeartbeatState(new byte[]{1}, 0L);
        assertNull(process.trustedUserIdOrValidate(state, "not-a-jwt", System.currentTimeMillis()));
    }

    @Test
    void nullStateFallsBackToFullValidation() {
        String token = JwtUtil.createToken("u1", 1L, 1L, ChronoUnit.HOURS);
        assertEquals("u1", process.trustedUserIdOrValidate(null, token, System.currentTimeMillis()));
    }
}
