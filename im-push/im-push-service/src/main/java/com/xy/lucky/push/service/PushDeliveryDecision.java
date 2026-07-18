package com.xy.lucky.push.service;

public record PushDeliveryDecision(boolean allowed, String reason) {

    public static PushDeliveryDecision allow() {
        return new PushDeliveryDecision(true, null);
    }

    public static PushDeliveryDecision skipped(String reason) {
        return new PushDeliveryDecision(false, reason);
    }
}
