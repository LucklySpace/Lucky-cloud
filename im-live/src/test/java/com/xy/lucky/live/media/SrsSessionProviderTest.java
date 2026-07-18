package com.xy.lucky.live.media;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SrsSessionProviderTest {

    private SrsSessionProvider provider;

    @BeforeEach
    void setUp() {
        provider = new SrsSessionProvider();
        Reflect.set(provider, "whipUrl", "http://srs:1985/rtc/v1/whip/");
        Reflect.set(provider, "whepUrl", "http://srs:1985/rtc/v1/whep/");
        Reflect.set(provider, "app", "live");
        Reflect.set(provider, "iceServersRaw", "stun:stun.l.google.com:19302,turn:turn.example.com:3478");
        Reflect.set(provider, "turnUsername", "u1");
        Reflect.set(provider, "turnCredential", "c1");
        Reflect.set(provider, "tokenTtlSeconds", 3600L);
    }

    @Test
    void issuesSrsDescriptorWithSanitizedStreamPrefix() {
        MediaSession session = provider.issue("room/9:1", "10001", "张三");

        assertEquals("srs", session.getProvider());
        assertEquals("room/9:1", session.getRoomId());
        assertEquals("10001", session.getIdentity());
        assertNull(session.getLivekit());

        MediaSession.Srs srs = session.getSrs();
        assertNotNull(srs);
        assertEquals("http://srs:1985/rtc/v1/whip/", srs.getWhipUrl());
        assertEquals("http://srs:1985/rtc/v1/whep/", srs.getWhepUrl());
        assertEquals("live", srs.getApp());
        // roomId 里的 / 和 : 被清洗为 -，避免污染 SRS stream 参数
        assertEquals("room-9-1", srs.getStreamPrefix());
        assertTrue(srs.getExpiresAt() > 0);
    }

    // TURN 凭据只作用于 turn:/turns: URL，STUN 不带凭据
    @Test
    void appliesTurnCredentialsOnlyToTurnServers() {
        MediaSession.Srs srs = provider.issue("r1", "10001", null).getSrs();

        assertEquals(2, srs.getIceServers().size());
        MediaSession.IceServer stun = srs.getIceServers().get(0);
        MediaSession.IceServer turn = srs.getIceServers().get(1);

        assertEquals("stun:stun.l.google.com:19302", stun.getUrls().get(0));
        assertNull(stun.getUsername());
        assertNull(stun.getCredential());

        assertEquals("turn:turn.example.com:3478", turn.getUrls().get(0));
        assertEquals("u1", turn.getUsername());
        assertEquals("c1", turn.getCredential());
    }

    // 凭据同时作用于 turn: 与 turns:(TLS)，且保留 ?transport= 查询串；STUN 仍不带凭据
    @Test
    void appliesCredentialsToBothTurnAndTurnsWithQueryParams() {
        Reflect.set(provider, "iceServersRaw",
                "stun:stun.l.google.com:19302,turn:turn.example.com:3478?transport=udp,turns:turn.example.com:5349?transport=tcp");

        MediaSession.Srs srs = provider.issue("r1", "10001", null).getSrs();
        assertEquals(3, srs.getIceServers().size());

        MediaSession.IceServer stun = srs.getIceServers().get(0);
        MediaSession.IceServer turn = srs.getIceServers().get(1);
        MediaSession.IceServer turns = srs.getIceServers().get(2);

        assertNull(stun.getUsername());
        assertEquals("turn:turn.example.com:3478?transport=udp", turn.getUrls().get(0));
        assertEquals("u1", turn.getUsername());
        assertEquals("c1", turn.getCredential());
        assertEquals("turns:turn.example.com:5349?transport=tcp", turns.getUrls().get(0));
        assertEquals("u1", turns.getUsername());
        assertEquals("c1", turns.getCredential());
    }

    @Test
    void turnWithoutConfiguredCredentialHasNoAuth() {
        Reflect.set(provider, "turnUsername", "");
        Reflect.set(provider, "turnCredential", "");

        MediaSession.Srs srs = provider.issue("r1", "10001", null).getSrs();
        MediaSession.IceServer turn = srs.getIceServers().get(1);
        assertNull(turn.getUsername());
        assertNull(turn.getCredential());
    }

    @Test
    void blankRoomIdRejected() {
        assertThrows(IllegalArgumentException.class, () -> provider.issue("  ", "10001", null));
    }
}
