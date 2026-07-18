package com.xy.lucky.live.media;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * SRS(WHIP/WHEP) 媒体会话签发。
 *
 * <p>SRS 是基于流的 SFU：每个参与者把自己的流以 {@code {streamPrefix}-{userId}} 推到应用
 * {@link #app} 下（WHIP），其他人按房间花名册逐个订阅（WHEP）。SRS 不做房间/成员治理，
 * 谁订阅谁完全由 im-meet 的房间花名册驱动。TURN 用于跨 NAT，必须随会话下发。</p>
 */
@Component
public class SrsSessionProvider implements MediaSessionProvider {

    /** WHIP 推流基址（客户端追加 ?app=&stream=）。 */
    @Value("${lucky.im.live.srs.whip-url:http://localhost:1985/rtc/v1/whip/}")
    private String whipUrl;

    /** WHEP 拉流基址（客户端追加 ?app=&stream=）。 */
    @Value("${lucky.im.live.srs.whep-url:http://localhost:1985/rtc/v1/whep/}")
    private String whepUrl;

    /** SRS 应用名。 */
    @Value("${lucky.im.live.srs.app:live}")
    private String app;

    /** 逗号分隔的 ICE server URL（STUN/TURN），如 stun:host:3478,turn:host:3478。 */
    @Value("${lucky.im.live.srs.ice-servers:stun:stun.l.google.com:19302}")
    private String iceServersRaw;

    /** TURN 用户名（作用于所有 turn:/turns: URL）。 */
    @Value("${lucky.im.live.srs.turn-username:}")
    private String turnUsername;

    /** TURN 凭据。 */
    @Value("${lucky.im.live.srs.turn-credential:}")
    private String turnCredential;

    @Value("${lucky.im.live.srs.token-ttl-seconds:7200}")
    private long tokenTtlSeconds;

    @Override
    public String provider() {
        return "srs";
    }

    @Override
    public MediaSession issue(String roomId, String userId, String displayName) {
        if (roomId == null || roomId.isBlank()) {
            throw new IllegalArgumentException("roomId is required");
        }
        long expiresAt = Instant.now().getEpochSecond() + Math.max(60L, tokenTtlSeconds);
        return MediaSession.builder()
                .provider(provider())
                .roomId(roomId)
                .identity(userId)
                .srs(MediaSession.Srs.builder()
                        .whipUrl(whipUrl)
                        .whepUrl(whepUrl)
                        .app(app)
                        .streamPrefix(sanitize(roomId))
                        .iceServers(parseIceServers())
                        .expiresAt(expiresAt)
                        .build())
                .build();
    }

    /** 流名前缀只保留 URL/流名安全字符，避免污染 SRS stream 参数。 */
    private String sanitize(String value) {
        return value.trim().replaceAll("[^A-Za-z0-9._-]", "-");
    }

    private List<MediaSession.IceServer> parseIceServers() {
        List<MediaSession.IceServer> servers = new ArrayList<>();
        if (iceServersRaw == null || iceServersRaw.isBlank()) {
            return servers;
        }
        boolean hasTurnCred = turnUsername != null && !turnUsername.isBlank();
        for (String raw : iceServersRaw.split(",")) {
            String url = raw.trim();
            if (url.isEmpty()) {
                continue;
            }
            boolean isTurn = url.startsWith("turn:") || url.startsWith("turns:");
            MediaSession.IceServer.IceServerBuilder builder = MediaSession.IceServer.builder()
                    .urls(List.of(url));
            if (isTurn && hasTurnCred) {
                builder.username(turnUsername).credential(turnCredential);
            }
            servers.add(builder.build());
        }
        return servers;
    }
}
