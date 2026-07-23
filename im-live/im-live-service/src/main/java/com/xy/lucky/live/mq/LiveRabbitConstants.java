package com.xy.lucky.live.mq;

/**
 * im-live 的 RabbitMQ 常量。
 *
 * <p>im-live 与 im-message 平级：各自消费 connect 直投的上行、各自向 connect 的 per-broker 队列
 * 发布下行，都挂在同一业务交换机 {@code IM-SERVER}（{@link com.xy.lucky.core.constants.IMConstant#MQ_EXCHANGE_NAME}）下。
 * connect 依 {@code routing-key} 把呼叫信令（{@code VIDEO_MESSAGE}）投到 {@link #UPSTREAM_ROUTING_KEY}，
 * 与消息类（{@code IM-MESSAGE}）分流。</p>
 */
public final class LiveRabbitConstants {

    private LiveRabbitConstants() {
    }

    /** 上行呼叫信令队列：本服务独占消费。 */
    public static final String UPSTREAM_QUEUE = "im.live.upstream.queue";

    /** 上行呼叫信令路由键：connect 把 VIDEO_MESSAGE 投递到此键，与消息类分流。 */
    public static final String UPSTREAM_ROUTING_KEY = "IM-LIVE";
}
