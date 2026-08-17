package com.xy.lucky.gateway.auth;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenAuthCacheTest {

    private static GatewayAuthProperties props(boolean enabled, long ttlSeconds) {
        GatewayAuthProperties properties = new GatewayAuthProperties();
        properties.getAuth().setTokenCacheEnabled(enabled);
        properties.getAuth().setTokenCacheTtlSeconds(ttlSeconds);
        properties.getAuth().setTokenCacheMaxSize(1000);
        return properties;
    }

    @Test
    void hitReturnsStoredUserWithinExp() {
        TokenAuthCache cache = new TokenAuthCache(props(true, 10));
        assertThat(cache.isEnabled()).isTrue();
        assertThat(cache.hitUserId("tok")).isNull();

        cache.store("tok", "u1", System.currentTimeMillis() + 60_000);
        assertThat(cache.hitUserId("tok")).isEqualTo("u1");
        assertThat(cache.hitUserId("other")).isNull();
    }

    @Test
    void alreadyExpiredTokenIsNotStored() {
        TokenAuthCache cache = new TokenAuthCache(props(true, 10));
        cache.store("tok", "u1", System.currentTimeMillis() - 1);
        assertThat(cache.hitUserId("tok")).isNull();
    }

    @Test
    void entryPastRealExpIsEvictedOnRead() throws InterruptedException {
        TokenAuthCache cache = new TokenAuthCache(props(true, 10));
        cache.store("tok", "u1", System.currentTimeMillis() + 40);
        Thread.sleep(60);
        // 未到 10s TTL，但已过令牌真实 exp → 不放行
        assertThat(cache.hitUserId("tok")).isNull();
    }

    @Test
    void disabledCacheNeverHits() {
        TokenAuthCache cache = new TokenAuthCache(props(false, 10));
        assertThat(cache.isEnabled()).isFalse();
        cache.store("tok", "u1", System.currentTimeMillis() + 60_000);
        assertThat(cache.hitUserId("tok")).isNull();
    }

    @Test
    void ttlZeroDisablesCache() {
        TokenAuthCache cache = new TokenAuthCache(props(true, 0));
        assertThat(cache.isEnabled()).isFalse();
    }
}
