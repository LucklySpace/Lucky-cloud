package com.xy.lucky.live.call;

import tools.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 媒体在房事件(join/leave)→ 呼叫状态机的投递通道。
 *
 * <p><b>为什么不直调</b>:媒体事件产生于「用户 WS 所连的 im-live 实例」,而会话状态机在
 * 「roomId 的 Kafka 分区 owner 实例」——多实例下两者常常不同,直调会把 CONNECTED 喂给
 * 没有该会话的实例,双方会合永远凑不齐,接通 15s 被误判 FAILED 强杀。
 *
 * <p>Kafka 模式:事件发到<b>与控制信令同一个 topic</b>(im.live.upstream),key=roomId——
 * 与 connect 上行同 key 同分区,天然路由到同一实例、且与控制信令全序(join 不会越过 accept)。
 * 必须同 topic:Kafka 同 group 跨 topic 的分区分配互相独立,两个 topic 到不了同一实例。
 *
 * <p>RabbitMQ 模式:退化为本机直调(Rabbit 单队列竞争消费无分区亲和,<b>多实例部署仅支持
 * Kafka 模式</b>;Rabbit 仅单实例语义,直调保持原行为零回归)。
 */
public interface CallMediaEventBus {

    /** 内部回环事件码(仅 im-live 自产自销,不进公共 IMessageType 码表)。 */
    int CODE_MEDIA_JOINED = 79101;
    int CODE_MEDIA_LEFT = 79102;

    void mediaJoined(String roomId, String userId);

    void mediaLeft(String roomId, String userId, String reason);

    /** Kafka:回环到 upstream topic(key=roomId,与控制信令同分区同实例且保序)。 */
    @Slf4j
    @Component
    @ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "kafka", matchIfMissing = true)
    class KafkaBus implements CallMediaEventBus {

        private static final ObjectMapper MAPPER = new ObjectMapper();

        private final KafkaTemplate<String, String> kafkaTemplate;
        private final String topic;

        public KafkaBus(KafkaTemplate<String, String> kafkaTemplate,
                        @Value("${lucky.im.live.kafka.upstream-topic:im.live.upstream}") String topic) {
            this.kafkaTemplate = kafkaTemplate;
            this.topic = topic;
        }

        @Override
        public void mediaJoined(String roomId, String userId) {
            publish(CODE_MEDIA_JOINED, roomId, userId, null);
        }

        @Override
        public void mediaLeft(String roomId, String userId, String reason) {
            publish(CODE_MEDIA_LEFT, roomId, userId, reason);
        }

        private void publish(int code, String roomId, String userId, String reason) {
            try {
                String body = MAPPER.writeValueAsString(Map.of(
                        "code", code,
                        "data", reason == null
                                ? Map.of("roomId", roomId, "userId", userId)
                                : Map.of("roomId", roomId, "userId", userId, "reason", reason)));
                // 异步发送结果不吞：broker 侧失败(超时/不可达)只在回调里可见,不阻塞媒体面
                kafkaTemplate.send(topic, roomId, body).whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.warn("媒体事件回环发布失败: event=call.media action=publish transport=kafka status=failed roomId={} userId={} code={} reason={}",
                                roomId, userId, code, ex.getMessage());
                    }
                });
            } catch (Exception e) {
                // 事件丢失的后果与原单实例宕机相当(超时兜底会收敛),记错误不阻断媒体面
                log.error("媒体事件回环发布失败: roomId={}, userId={}, code={}", roomId, userId, code, e);
            }
        }
    }

    /** Rabbit/无 Kafka:本机直调(单实例语义,与改造前行为一致)。 */
    @Component
    @ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
    class DirectBus implements CallMediaEventBus {

        private final CallSessionManager callSessionManager;

        public DirectBus(CallSessionManager callSessionManager) {
            this.callSessionManager = callSessionManager;
        }

        @Override
        public void mediaJoined(String roomId, String userId) {
            callSessionManager.onMediaJoined(roomId, userId);
        }

        @Override
        public void mediaLeft(String roomId, String userId, String reason) {
            callSessionManager.onMediaLeft(roomId, userId, reason);
        }
    }
}
