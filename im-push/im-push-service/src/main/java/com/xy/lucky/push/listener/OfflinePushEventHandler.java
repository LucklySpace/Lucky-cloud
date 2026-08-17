package com.xy.lucky.push.listener;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 离线推送事件处理：Rabbit / Kafka 两个 MQ 入口共用同一份语义。
 *
 * <p>上游 im-message 的 {@code DefaultOfflinePushService} 按 {@code MessageBrokerPublisher.transport()}
 * 选目标——rabbitmq → routing key {@code IM-PUSH-OFFLINE}；kafka → topic {@code im.push.offline}。
 * 两条入口都把原始 JSON 交到这里，收敛到唯一的
 * {@link PushTaskService#enqueueOffline} 去重/落库/重试链路，保证两种 broker 模式行为一致。</p>
 *
 * <p>脏数据（空载荷、解析失败）只记日志直接丢弃；入队失败抛出异常，由各自 MQ 容器按其重试策略兜底
 * （Rabbit → Spring Retry 后进 DLQ；Kafka → 容器默认错误处理器重试后跳过该条）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OfflinePushEventHandler {

    private final ObjectMapper objectMapper;
    private final PushTaskService pushTaskService;

    public void handle(String payload) {
        if (!StringUtils.hasText(payload)) {
            return;
        }
        OfflinePushCommand command;
        try {
            command = objectMapper.readValue(payload, OfflinePushCommand.class);
        } catch (Exception e) {
            log.warn("离线推送事件解析失败，忽略脏数据: err={}, payload={}", e.getMessage(), payload);
            return;
        }
        try {
            pushTaskService.enqueueOffline(command);
        } catch (Exception e) {
            log.warn("离线推送事件入队失败，将交给 MQ 容器重试: messageId={}, err={}",
                    command.getMessageId(), e.getMessage());
            throw new IllegalStateException(e);
        }
    }
}
