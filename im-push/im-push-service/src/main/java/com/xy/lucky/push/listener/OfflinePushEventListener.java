package com.xy.lucky.push.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushRabbitConstants;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Slf4j
@Component
@RequiredArgsConstructor
public class OfflinePushEventListener {

    private final ObjectMapper objectMapper;
    private final PushTaskService pushTaskService;

    @RabbitListener(queues = "${lucky.im.push.rabbit.offline-queue:" + PushRabbitConstants.OFFLINE_QUEUE + "}")
    public void onMessage(String payload) {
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
            log.warn("离线推送事件入队失败，将交给 Rabbit 重试: messageId={}, err={}",
                    command.getMessageId(), e.getMessage());
            throw new IllegalStateException(e);
        }
    }
}
