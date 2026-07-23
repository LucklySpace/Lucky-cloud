package com.xy.lucky.message.mq;

import java.util.concurrent.CompletableFuture;

public interface MessageBrokerPublisher {

    CompletableFuture<BrokerPublishResult> publishConfirmed(String destination, String key, String payload, String correlationId);

    void publish(String destination, String key, String payload);

    default void publishDelayed(String destination, String key, String payload, long delayMs) {
        publish(destination, key, payload);
    }

    String connectDownlinkDestination(String brokerId);

    String transport();
}
