package com.xy.lucky.message.listener;

import com.xy.lucky.message.config.MessageRabbitConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 消费禁言延迟死信消息，发送禁言解除提示。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class MuteReleaseDeadLetterListener {

    private final MuteReleaseHandler muteReleaseHandler;

    @RabbitListener(queues = "${lucky.im.message.rabbit.mute.release-queue:" + MessageRabbitConstants.MUTE_RELEASE_QUEUE + "}")
    public void onMuteRelease(String body) {
        muteReleaseHandler.handle(body);
    }
}
