package com.xy.lucky.push.provider;

import com.xy.lucky.rpc.api.push.enums.PushResultStatus;

public record ProviderPushResult(
        PushResultStatus status,
        String providerMessageId,
        String errorCode,
        String errorMessage
) {

    public static ProviderPushResult sent(String providerMessageId) {
        return new ProviderPushResult(PushResultStatus.SENT, providerMessageId, null, null);
    }

    public static ProviderPushResult skipped(String message) {
        return new ProviderPushResult(PushResultStatus.SKIPPED, null, "SKIPPED", message);
    }

    public static ProviderPushResult failed(String code, String message) {
        return new ProviderPushResult(PushResultStatus.FAILED, null, code, message);
    }

    public static ProviderPushResult invalidToken(String code, String message) {
        return new ProviderPushResult(PushResultStatus.INVALID_TOKEN, null, code, message);
    }
}
