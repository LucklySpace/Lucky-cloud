package com.xy.lucky.live.media;

import com.xy.lucky.live.livekit.LiveKitTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveKitSessionProviderTest {

    private LiveKitSessionProvider provider;

    @BeforeEach
    void setUp() {
        LiveKitTokenProvider tokenProvider = new LiveKitTokenProvider();
        Reflect.set(tokenProvider, "serverUrl", "ws://livekit:7880");
        Reflect.set(tokenProvider, "apiKey", "devkey");
        Reflect.set(tokenProvider, "apiSecret", "secret");
        Reflect.set(tokenProvider, "tokenTtlSeconds", 7200L);
        Reflect.set(tokenProvider, "roomPrefix", "im-call");

        provider = new LiveKitSessionProvider();
        Reflect.set(provider, "liveKitTokenProvider", tokenProvider);
    }

    @Test
    void issuesLiveKitDescriptorWithSignedJwt() {
        MediaSession session = provider.issue("100", "10001", "张三");

        assertEquals("livekit", session.getProvider());
        assertEquals("100", session.getRoomId());
        assertEquals("10001", session.getIdentity());
        assertNull(session.getSrs());

        MediaSession.LiveKit lk = session.getLivekit();
        assertNotNull(lk);
        assertEquals("ws://livekit:7880", lk.getServerUrl());
        assertEquals("im-call-100", lk.getRoom());
        assertTrue(lk.getExpiresAt() > 0);
        // JWT 三段式 header.payload.signature
        assertEquals(3, lk.getToken().split("\\.").length);
    }
}
