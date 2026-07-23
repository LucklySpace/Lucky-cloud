package com.xy.lucky.message.listener;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaMuteReleaseListener {

    private final MuteReleaseHandler muteReleaseHandler;

    @KafkaListener(
            topics = "${lucky.im.message.kafka.mute-release-topic:im.message.mute.release}",
            groupId = "${lucky.im.message.kafka.mute-release-group:im-message}")
    public void onMuteRelease(String body) {
        muteReleaseHandler.handle(body);
    }
}
