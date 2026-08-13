package com.xy.lucky.message.push;

import tools.jackson.databind.JsonNode;
import com.xy.lucky.message.config.MessageRabbitConstants;
import com.xy.lucky.message.message.outbox.OutboxRecordService;
import com.xy.lucky.message.mq.MessageBrokerPublisher;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushPriority;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 离线推送触发桥。
 *
 * <p>消息服务只产生离线推送事件，不再持有设备 Token、厂商通道和重试逻辑；真正投递由 im-push 负责。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DefaultOfflinePushService implements OfflinePushTrigger {

    @Value("${lucky.im.push.bridge-enabled:true}")
    private boolean bridgeEnabled;

    @Value("${lucky.im.message.rabbit.push-offline.routing-key:" + MessageRabbitConstants.PUSH_OFFLINE_ROUTING_KEY + "}")
    private String pushOfflineRoutingKey;

    @Value("${lucky.im.push.kafka.offline-topic:im.push.offline}")
    private String pushOfflineKafkaTopic;

    @Value("${lucky.im.push.bridge-confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

    @Value("${lucky.im.push.bridge-retry-delay-ms:5000}")
    private long retryDelayMs;

    private final OutboxRecordService outboxRecordService;
    private final MessageBrokerPublisher messageBrokerPublisher;
    private final AtomicLong eventSeq = new AtomicLong();

    /** 独立线程池：推送事件持久化与消息主链路隔离，队列满时由调用线程兜底执行，不丢唤醒事件。 */
    private ExecutorService pushExecutor;

    @PostConstruct
    public void init() {
        this.pushExecutor = new ThreadPoolExecutor(
                2, 4, 60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(2000),
                r -> {
                    Thread t = new Thread(r, "offline-push");
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.CallerRunsPolicy());
        log.info("离线推送可靠桥启动: enabled={}, routingKey={}", bridgeEnabled, pushOfflineRoutingKey);
    }

    @PreDestroy
    public void destroy() {
        if (pushExecutor != null) {
            pushExecutor.shutdown();
        }
    }

    @Override
    public void onOffline(List<String> offlineUserIds, Integer envelopeCode, Object payload, String messageId) {
        if (!bridgeEnabled || CollectionUtils.isEmpty(offlineUserIds)) {
            return;
        }
        final JsonNode body = safeParse(payload);
        pushExecutor.execute(() -> publishReliable(offlineUserIds, envelopeCode, body, messageId));
    }

    private void publishReliable(List<String> offlineUserIds, Integer envelopeCode, JsonNode body, String messageId) {
        OfflinePushCommand command = buildCommand(offlineUserIds, envelopeCode, body, messageId);
        String outboxMessageId = resolveOutboxMessageId(messageId);
        Long shardKey = shardKeyOf(command.getSessionId(), outboxMessageId);
        try {
            String payload = JacksonUtils.toJSONString(command);
            if (payload == null) {
                // toJSONString 失败吞异常返回 null；null 直插 im_outbox 必违反非空约束，提前拦下留清晰现场
                log.error("离线推送命令序列化失败，事件丢弃: messageId={}, receivers={}", messageId, offlineUserIds.size());
                return;
            }
            String destination = "kafka".equalsIgnoreCase(messageBrokerPublisher.transport())
                    ? pushOfflineKafkaTopic
                    : pushOfflineRoutingKey;
            Long outboxId = outboxRecordService.createPending(
                    outboxMessageId,
                    command.getSessionId(),
                    payload,
                    messageBrokerPublisher.transport(),
                    destination
            );
            publishOutbox(outboxId, shardKey, payload);
        } catch (Exception e) {
            log.warn("离线推送事件持久化失败: messageId={}, receivers={}, err={}", messageId, offlineUserIds.size(), e.getMessage());
        }
    }

    private void publishOutbox(Long outboxId, Long shardKey, String payload) {
        String destination = "kafka".equalsIgnoreCase(messageBrokerPublisher.transport())
                ? pushOfflineKafkaTopic
                : pushOfflineRoutingKey;
        messageBrokerPublisher.publishConfirmed(destination, String.valueOf(shardKey), payload, "push-offline:" + outboxId)
                .orTimeout(Math.max(1000L, confirmTimeoutMs), TimeUnit.MILLISECONDS)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        markPendingForRetry(outboxId, shardKey, "confirm timeout: " + ex.getMessage());
                        return;
                    }
                    if (result != null && result.success()) {
                        outboxRecordService.markSent(outboxId, shardKey, 1);
                        return;
                    }
                    markPendingForRetry(outboxId, shardKey, result == null ? "no confirm" : result.reason());
                });
    }

    private void markPendingForRetry(Long outboxId, Long shardKey, String reason) {
        outboxRecordService.markPendingForRetry(
                outboxId,
                shardKey,
                1,
                System.currentTimeMillis() + Math.max(1000L, retryDelayMs),
                reason
        );
    }

    private OfflinePushCommand buildCommand(List<String> offlineUserIds, Integer envelopeCode,
                                            JsonNode body, String messageId) {
        String senderId = firstText(body, "senderId", "fromId", "sendId", "fromUserId");
        String sessionId = firstText(body, "sessionId", "roomId", "chatId", "toId");
        PushCategory category = categoryOf(envelopeCode);

        Map<String, String> data = new HashMap<>();
        putIfPresent(data, "envelopeCode", envelopeCode == null ? null : String.valueOf(envelopeCode));
        putIfPresent(data, "sessionId", sessionId);
        putIfPresent(data, "senderId", senderId);
        putIfPresent(data, "messageId", messageId);

        OfflinePushCommand command = new OfflinePushCommand();
        command.setReceiverIds(offlineUserIds);
        command.setMessageId(messageId);
        command.setEnvelopeCode(envelopeCode);
        command.setCategory(category);
        command.setSenderId(senderId);
        command.setSessionId(sessionId);
        command.setCollapseKey(sessionId);
        command.setTtl(Duration.ofHours(24));
        command.setData(data);
        command.setPriority(category == PushCategory.BUSINESS ? PushPriority.NORMAL : PushPriority.HIGH);
        return command;
    }

    private PushCategory categoryOf(Integer envelopeCode) {
        if (envelopeCode == null) {
            return PushCategory.MESSAGE;
        }
        return switch (envelopeCode) {
            case 1002 -> PushCategory.CALL;
            case 903 -> PushCategory.BUSINESS;
            case 900 -> PushCategory.SYSTEM;
            default -> PushCategory.MESSAGE;
        };
    }

    private JsonNode safeParse(Object payload) {
        if (payload == null) {
            return null;
        }
        try {
            return payload instanceof String s
                    ? JacksonUtils.parseJSONObject(s)
                    : JacksonUtils.parseJSONObject(payload);
        } catch (Exception e) {
            return null;
        }
    }

    private String firstText(JsonNode node, String... keys) {
        if (node == null) {
            return null;
        }
        for (String key : keys) {
            JsonNode v = node.get(key);
            if (v != null && !v.isNull() && !v.asText().isBlank()) {
                return v.asText();
            }
        }
        return null;
    }

    private void putIfPresent(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }

    private String resolveOutboxMessageId(String messageId) {
        if (parseLongOrNull(messageId) != null) {
            return messageId.trim();
        }
        long generated = (System.currentTimeMillis() << 20) | (eventSeq.incrementAndGet() & 0xFFFFF);
        return String.valueOf(generated);
    }

    private Long shardKeyOf(String sessionId, String messageId) {
        Long sessionKey = parseLongOrNull(sessionId);
        return sessionKey != null ? sessionKey : parseLongOrNull(messageId);
    }

    private Long parseLongOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
