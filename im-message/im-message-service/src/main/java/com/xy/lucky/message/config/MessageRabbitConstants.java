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
}
