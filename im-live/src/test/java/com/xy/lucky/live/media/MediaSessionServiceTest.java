package com.xy.lucky.live.media;

import com.xy.lucky.live.livekit.LiveKitTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 配置切换：activeProvider 决定实际后端，未知值回退 livekit。 */
class MediaSessionServiceTest {

    private LiveKitSessionProvider livekit;
    private SrsSessionProvider srs;

    @BeforeEach
    void setUp() {
        LiveKitTokenProvider tokenProvider = new LiveKitTokenProvider();
        Reflect.set(tokenProvider, "serverUrl", "ws://livekit:7880");
        Reflect.set(tokenProvider, "apiKey", "devkey");
        Reflect.set(tokenProvider, "apiSecret", "secret");
        Reflect.set(tokenProvider, "tokenTtlSeconds", 7200L);
        Reflect.set(tokenProvider, "roomPrefix", "im-call");
        livekit = new LiveKitSessionProvider();
        Reflect.set(livekit, "liveKitTokenProvider", tokenProvider);

        srs = new SrsSessionProvider();
        Reflect.set(srs, "whipUrl", "http://srs:1985/rtc/v1/whip/");
        Reflect.set(srs, "whepUrl", "http://srs:1985/rtc/v1/whep/");
        Reflect.set(srs, "app", "live");
        Reflect.set(srs, "iceServersRaw", "stun:stun.l.google.com:19302");
        Reflect.set(srs, "turnUsername", "");
        Reflect.set(srs, "turnCredential", "");
        Reflect.set(srs, "tokenTtlSeconds", 3600L);
    }

    private MediaSessionService service(String active) {
        MediaSessionService svc = new MediaSessionService();
        Reflect.set(svc, "liveKitSessionProvider", livekit);
        Reflect.set(svc, "srsSessionProvider", srs);
        Reflect.set(svc, "activeProvider", active);
        svc.init();
        return svc;
    }

    @Test
    void routesToLiveKitWhenConfigured() {
        assertEquals("livekit", service("livekit").issue("100", "10001", "张三").getProvider());
    }

    @Test
    void routesToSrsWhenConfigured() {
        assertEquals("srs", service("srs").issue("100", "10001", "张三").getProvider());
    }

    @Test
    void unknownProviderFallsBackToLiveKit() {
        assertEquals("livekit", service("unknown-xyz").issue("100", "10001", "张三").getProvider());
    }
}
