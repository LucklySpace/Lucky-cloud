package com.xy.lucky.live.media;

import com.xy.lucky.live.livekit.LiveKitAccessToken;
import com.xy.lucky.live.livekit.LiveKitTokenProvider;
import org.springframework.stereotype.Component;

/**
 * LiveKit 媒体会话签发入口。
 *
 * <p>系统只有一个媒体后端，不再保留 provider 接口和单实现适配器。上层只依赖本服务，
 * token 的签名细节仍封装在 {@link LiveKitTokenProvider}。</p>
 */
@Component
public class MediaSessionService {

    public static final String PROVIDER = "livekit";

    private final LiveKitTokenProvider liveKitTokenProvider;

    public MediaSessionService(LiveKitTokenProvider liveKitTokenProvider) {
        this.liveKitTokenProvider = liveKitTokenProvider;
    }

    /** 为参与者签发媒体会话（LiveKit：serverUrl + 本人 token）。 */
    public MediaSession issue(String roomId, String userId, String displayName) {
        LiveKitAccessToken token = liveKitTokenProvider.issue(roomId, userId, displayName);
        return MediaSession.builder()
                .provider(PROVIDER)
                .roomId(roomId)
                .identity(userId)
                .livekit(MediaSession.LiveKit.builder()
                        .serverUrl(token.getServerUrl())
                        .room(token.getRoomName())
                        .token(token.getToken())
                        .expiresAt(token.getExpiresAt())
                        .build())
                .build();
    }

}
