package com.xy.lucky.live.livekit;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LiveKitAccessToken {

    private final String serverUrl;
    private final String roomName;
    private final String identity;
    private final String token;
    private final long expiresAt;
}
