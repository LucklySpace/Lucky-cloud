package com.xy.lucky.push.config;

/**
 * im-push RabbitMQ topology constants.
 */
public final class PushRabbitConstants {

    private PushRabbitConstants() {
    }

    public static final String OFFLINE_QUEUE = "im.push.offline.queue";
    public static final String OFFLINE_ROUTING_KEY = "IM-PUSH-OFFLINE";
    public static final String OFFLINE_DLQ = "im.push.offline.dlq";
    public static final String OFFLINE_DLQ_ROUTING_KEY = "IM-PUSH-OFFLINE-DLQ";
}
