package com.xy.lucky.push.listener;

import com.xy.lucky.push.config.PushRabbitConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Rabbit 离线推送入口（{@code lucky.im.mq.type=rabbitmq} 时启用）。
 *
 * <p>与 Kafka 入口共用 {@link OfflinePushEventHandler}：入队失败抛异常 → Spring Retry
 * 按配置重试后经 {@code x-dead-letter-*} 进 {@code im.push.offline.dlq}。</p>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class OfflinePushEventListener {

    private final OfflinePushEventHandler offlinePushEventHandler;

    @RabbitListener(queues = "${lucky.im.push.rabbit.offline-queue:" + PushRabbitConstants.OFFLINE_QUEUE + "}")
    public void onMessage(String payload) {
        offlinePushEventHandler.handle(payload);
    }
}
