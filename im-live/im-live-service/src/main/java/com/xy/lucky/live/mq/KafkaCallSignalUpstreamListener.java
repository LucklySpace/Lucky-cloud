package com.xy.lucky.live.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaCallSignalUpstreamListener {

    private final CallSignalUpstreamListener delegate;

    @KafkaListener(
            topics = "${lucky.im.live.kafka.upstream-topic:im.live.upstream}",
            groupId = "${lucky.im.live.kafka.consumer-group:im-live}",
            concurrency = "${lucky.im.live.kafka.concurrency:4}")
    public void onUpstream(String body) {
        try {
            delegate.handle(body);
        } catch (Exception e) {
            log.error("处理 Kafka 上行呼叫信令失败: event=call.signal action=consume transport=kafka status=failed payloadSize={} reason={}",
                    payloadSize(body), e.getMessage(), e);
        }
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
