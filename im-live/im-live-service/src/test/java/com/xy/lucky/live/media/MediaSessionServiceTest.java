package com.xy.lucky.live.media;

import com.xy.lucky.live.livekit.LiveKitAccessToken;
import com.xy.lucky.live.livekit.LiveKitTokenProvider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaSessionServiceTest {

    @Test
    void issuesLiveKitSessionWithoutProviderAdapter() {
        LiveKitTokenProvider tokenProvider = mock(LiveKitTokenProvider.class);
        when(tokenProvider.issue("room-1", "10001", "Alice"))
                .thenReturn(new LiveKitAccessToken("ws://livekit", "room-1", "10001", "token", 123L));

        MediaSession session = new MediaSessionService(tokenProvider).issue("room-1", "10001", "Alice");

        assertThat(session.getProvider()).isEqualTo("livekit");
        assertThat(session.getRoomId()).isEqualTo("room-1");
        assertThat(session.getIdentity()).isEqualTo("10001");
        assertThat(session.getLivekit().getServerUrl()).isEqualTo("ws://livekit");
        assertThat(session.getLivekit().getToken()).isEqualTo("token");
    }
}
