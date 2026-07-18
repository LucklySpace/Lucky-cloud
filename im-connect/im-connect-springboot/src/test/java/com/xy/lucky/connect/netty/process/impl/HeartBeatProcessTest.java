package com.xy.lucky.connect.netty.process.impl;

import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import com.xy.lucky.core.utils.JwtUtil;
import org.junit.jupiter.api.Test;

import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
}
