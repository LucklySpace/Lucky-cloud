package com.xy.lucky.live.media;

import com.xy.lucky.live.livekit.LiveKitAccessToken;
import com.xy.lucky.live.livekit.LiveKitTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * LiveKit 媒体会话签发：包一层已有的 {@link LiveKitTokenProvider}，
 * 把其签发的 JWT/URL 映射为统一的 {@link MediaSession}。
 */
@Component
public class LiveKitSessionProvider implements MediaSessionProvider {

    @Autowired
    private LiveKitTokenProvider liveKitTokenProvider;

    @Override
    public String provider() {
        return "livekit";
    }

    @Override
    public MediaSession issue(String roomId, String userId, String displayName) {
        LiveKitAccessToken token = liveKitTokenProvider.issue(roomId, userId, displayName);
        return MediaSession.builder()
                .provider(provider())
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
