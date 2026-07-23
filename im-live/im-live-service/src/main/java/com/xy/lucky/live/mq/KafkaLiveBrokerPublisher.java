package com.xy.lucky.live.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
public class KafkaLiveBrokerPublisher implements LiveBrokerPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${lucky.im.connect.kafka.downlink-topic-prefix:im.connect.downlink.}")
    private String connectDownlinkTopicPrefix;

    @Override
    public void publishDownlink(String brokerId, String payload) {
        String topic = connectDownlinkTopicPrefix + brokerId;
        kafkaTemplate.send(topic, brokerId, payload)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.warn("call 下行 Kafka 发布失败: topic={}, brokerId={}, err={}", topic, brokerId, ex.getMessage());
                    }
                });
    }

    @Override
    public String transport() {
        return "kafka";
    }
}
