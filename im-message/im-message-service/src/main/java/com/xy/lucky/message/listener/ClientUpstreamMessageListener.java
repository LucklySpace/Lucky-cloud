package com.xy.lucky.message.listener;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.message.config.MessageRabbitConstants;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * 消费 connect 模块上行消息并转交消息业务服务处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClientUpstreamMessageListener {

    private final MessageService messageService;
    private final Map<IMessageType, BiConsumer<IMessageWrap<Object>, String>> handlerMap = new EnumMap<>(IMessageType.class);

    @Value("${lucky.im.message.rabbit.upstream.queue:" + MessageRabbitConstants.UPSTREAM_QUEUE + "}")
    private String upstreamQueueName;

    @RabbitListener(queues = "${lucky.im.message.rabbit.upstream.queue:" + MessageRabbitConstants.UPSTREAM_QUEUE + "}")
    public void onUpstreamMessage(String body) {
        IMessageWrap<Object> wrap = JacksonUtils.parseObject(body, IMessageWrap.class);
        if (wrap == null || wrap.getCode() == null) {
            log.warn("上行消息反序列化失败或 code 为空，queue={}, body={}", upstreamQueueName, body);
            return;
        }

        IMessageType messageType = IMessageType.getByCode(wrap.getCode());
        if (messageType == null) {
            log.warn("上行消息类型未知: code={}, body={}", wrap.getCode(), body);
            return;
        }

        String fromId = Optional.ofNullable(wrap.getMetadata()).map(m -> m.get("fromId")).orElse(null);
        if (!StringUtils.hasText(fromId)) {
            fromId = Optional.ofNullable(wrap.getMetadata()).map(m -> m.get("fromUserId")).orElse(null);
        }
        BiConsumer<IMessageWrap<Object>, String> handler = handlerMap.get(messageType);
        if (handler == null) {
            log.debug("忽略不支持的上行消息类型: type={}, requestId={}", messageType, wrap.getRequestId());
            return;
        }
        invokeSafely(messageType, wrap, fromId, handler);
    }

    /**
     * 构建消息类型到处理器的映射，避免 switch 逻辑持续膨胀。
     */
    @PostConstruct
    void initHandlers() {
        handlerMap.put(IMessageType.SINGLE_MESSAGE, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMSingleMessage.class, messageService::sendSingleMessage));
        handlerMap.put(IMessageType.GROUP_MESSAGE, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMGroupMessage.class, messageService::sendGroupMessage));
        handlerMap.put(IMessageType.VIDEO_MESSAGE, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMVideoMessage.class, messageService::sendVideoMessage));
        handlerMap.put(IMessageType.GROUP_OPERATION, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMGroupAction.class, messageService::sendGroupAction));
        handlerMap.put(IMessageType.MESSAGE_OPERATION, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMessageAction.class, messageService::recallMessage));
        // 业务 ACK：客户端确认已收到消息（userId 取自上行 metadata/fromId，避免伪造）
        handlerMap.put(IMessageType.ACK, this::consumeAck);
    }

    private void consumeAck(IMessageWrap<Object> wrap, String fromId) {
        if (!StringUtils.hasText(fromId)) {
            return;
        }
        Map<String, Object> map = JacksonUtils.parseObject(wrap.getData(), Map.class);
        if (map == null) {
            return;
        }
        Object mid = map.get("messageId");
        if (mid == null) {
            return;
        }
        String messageId = String.valueOf(mid);
        if (!StringUtils.hasText(messageId)) {
            return;
        }
        messageService.acknowledge(messageId, fromId);
    }

    private void invokeSafely(IMessageType messageType,
                              IMessageWrap<Object> wrap,
                              String fromId,
                              BiConsumer<IMessageWrap<Object>, String> handler) {
        try {
            handler.accept(wrap, fromId);
        } catch (Exception e) {
            log.error("处理上行消息失败: type={}, requestId={}", messageType, wrap.getRequestId(), e);
        }
    }

    /**
     * 统一解码并补齐 fromId，保证客户端不可伪造发送者身份。
     */
    private <T extends IMessage> void decodeAndConsume(IMessageWrap<Object> wrap,
                                                       String fromId,
                                                       Class<T> targetClass,
                                                       java.util.function.Consumer<T> consumer) {
        T message = JacksonUtils.parseObject(wrap.getData(), targetClass);
        if (message == null) {
            log.warn("上行消息体解析失败: type={}, requestId={}, targetClass={}",
                    wrap.getCode(), wrap.getRequestId(), targetClass.getSimpleName());
            return;
        }
        if (StringUtils.hasText(fromId)) {
            message.setFromId(fromId);
        }
        consumer.accept(message);
    }
}
