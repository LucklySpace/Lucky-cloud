package com.xy.lucky.push.provider;

import java.util.Map;

public record PushMessagePayload(
        String title,
        String body,
        String collapseKey,
        int ttlSeconds,
        Integer badge,
        boolean silent,
        boolean highPriority,
        Map<String, String> data
) {
}
