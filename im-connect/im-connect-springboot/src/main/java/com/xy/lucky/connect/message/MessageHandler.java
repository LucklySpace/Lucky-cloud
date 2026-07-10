package com.xy.lucky.connect.message;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.process.impl.*;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class MessageHandler {

    private final GroupMessageProcess groupMessageProcess;

    private final SingleMessageProcess singleMessageProcess;

    private final VideoMessageProcess videoMessageProcess;

    private final ForceLogoutProcess forceLogoutProcess;

    private final GroupOperationProcess groupOperationProcess;

    private final MessageActionProcess messageActionProcess;

    private final SendFailedProcess sendFailedProcess;

    private final ReadCursorProcess readCursorProcess;

    private final BusinessNotificationProcess businessNotificationProcess;

    /** 下行消息处理入口，由 {@code RabbitMQService} 的监听器直接调用。 */
    public void handleMessage(String body) {
        if (StringUtils.isBlank(body) || body.trim().isEmpty()) {
            log.warn("收到空消息体，忽略处理");
            return;
        }

        // 跨服务 MQ 载荷为纯 JSON（im-message 侧 toJSONString 输出，无 WRAPPER_ARRAY 类型标记），
        // 必须用纯 JSON 解析；若用类型化 MAPPER 会抛 MismatchedInputException 致全部下行消息丢失。
        IMessageWrap<Object> messageWrap = JacksonUtil.parsePlainObject(body, IMessageWrap.class);
        if (Objects.isNull(messageWrap)) {
            log.warn("反序列化结果为 null，body={}", safeTruncate(body));
            return;
        }

        IMessageType msgType = IMessageType.getByCode(messageWrap.getCode());
        if (Objects.isNull(msgType)) {
            log.warn("未知的消息类型: code={}, body={}", messageWrap.getCode(), safeTruncate(body));
            return;
        }

        try {
            switch (msgType) {
                case SINGLE_MESSAGE -> singleMessageProcess.dispose(messageWrap);
                case GROUP_MESSAGE -> groupMessageProcess.dispose(messageWrap);
                case VIDEO_MESSAGE -> videoMessageProcess.dispose(messageWrap);
                case FORCE_LOGOUT -> forceLogoutProcess.dispose(messageWrap);
                case GROUP_OPERATION -> groupOperationProcess.dispose(messageWrap);
                case MESSAGE_OPERATION -> messageActionProcess.dispose(messageWrap);
                case SEND_FAILED -> sendFailedProcess.dispose(messageWrap);
                case READ_CURSOR_UPDATED -> readCursorProcess.dispose(messageWrap);
                case BUSINESS_NOTIFICATION -> businessNotificationProcess.dispose(messageWrap);
                default -> log.warn("没有为消息类型 {} 注册处理器，忽略该消息", msgType);
            }
            log.debug("消息分发完成，type={}, requestId={}", msgType, messageWrap.getRequestId());
        } catch (Exception e) {
            log.error("处理消息时出错，type={}, requestId={}, err={}", msgType, messageWrap.getRequestId(), e.getMessage(), e);
            // 不能吞：RabbitMQService 仅在本方法抛异常时 basicNack，否则一律 basicAck。
            // 吞掉会让「手动 ACK + nack」形同虚设——推送失败的消息被静默确认并丢失。
            // 注：上面的畸形消息（反序列化为 null / 未知类型）属不可重试的毒消息，仍走 return → ACK 丢弃。
            throw new IllegalStateException(
                    "下行消息处理失败: type=" + msgType + ", requestId=" + messageWrap.getRequestId(), e);
        }
    }

    private String safeTruncate(String s) {
        if (s == null) return "<null>";
        int max = 512;
        return s.length() <= max ? s : s.substring(0, max) + "...(truncated)";
    }
}
