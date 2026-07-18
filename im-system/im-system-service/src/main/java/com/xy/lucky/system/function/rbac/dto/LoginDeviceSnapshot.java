package com.xy.lucky.system.function.rbac.dto;

import java.time.OffsetDateTime;

public record LoginDeviceSnapshot(
        Long userId,
        String clientIp,
        String userAgent,
        String deviceKey,
        String deviceFingerprint,
        String deviceType,
        String osName,
        String browserName,
        OffsetDateTime loginAt
) {
}
