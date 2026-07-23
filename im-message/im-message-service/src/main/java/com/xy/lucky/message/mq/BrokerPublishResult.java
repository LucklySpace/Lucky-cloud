package com.xy.lucky.message.mq;

public record BrokerPublishResult(boolean success, boolean unroutable, String reason) {

    public static BrokerPublishResult ok() {
        return new BrokerPublishResult(true, false, null);
    }

    public static BrokerPublishResult retryableFailure(String reason) {
        return new BrokerPublishResult(false, false, reason);
    }

    public static BrokerPublishResult unroutable(String reason) {
        return new BrokerPublishResult(false, true, reason);
    }
}
