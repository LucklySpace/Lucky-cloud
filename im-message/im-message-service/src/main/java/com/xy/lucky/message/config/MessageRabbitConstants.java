package com.xy.lucky.message.config;

/**
 * message-service RabbitMQ 常量
 */
public final class MessageRabbitConstants {

    private MessageRabbitConstants() {
    }

    public static final String UPSTREAM_QUEUE = "im.message.upstream.queue";
    public static final String UPSTREAM_ROUTING_KEY = "IM-MESSAGE";

    public static final String MUTE_DELAY_QUEUE = "im.message.mute.delay.queue";
    public static final String MUTE_DELAY_ROUTING_KEY = "IM-MUTE-DELAY";

    public static final String MUTE_RELEASE_QUEUE = "im.message.mute.release.queue";
    public static final String MUTE_RELEASE_ROUTING_KEY = "IM-MUTE-RELEASE";

    public static final String PUSH_OFFLINE_QUEUE = "im.push.offline.queue";
    public static final String PUSH_OFFLINE_ROUTING_KEY = "IM-PUSH-OFFLINE";
    public static final String PUSH_OFFLINE_DLQ = "im.push.offline.dlq";
    public static final String PUSH_OFFLINE_DLX_ROUTING_KEY = "IM-PUSH-OFFLINE-DLQ";
}
