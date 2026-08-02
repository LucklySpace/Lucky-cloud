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
        if (StringUtils.isBlank(body)) {
            log.warn("下行消息处理跳过: event=connect.downlink action=parse status=skipped reason=empty_payload");
            return;
        }

        // 跨服务 MQ 载荷为纯 JSON（im-message 侧 toJSONString 输出，无 WRAPPER_ARRAY 类型标记），
        // 必须用纯 JSON 解析；若用类型化 MAPPER 会抛 MismatchedInputException 致全部下行消息丢失。
        IMessageWrap<Object> messageWrap = JacksonUtil.parsePlainObject(body, IMessageWrap.class);
        if (Objects.isNull(messageWrap)) {
            log.warn("下行消息解析失败: event=connect.downlink action=parse status=failed payloadSize={} reason=null_wrapper",
                    payloadSize(body));
            return;
        }

        IMessageType msgType = IMessageType.getByCode(messageWrap.getCode());
        if (Objects.isNull(msgType)) {
            log.warn("下行消息类型未知: event=connect.downlink action=route status=skipped code={} requestId={} payloadSize={}",
                    messageWrap.getCode(), messageWrap.getRequestId(), payloadSize(body));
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
                default -> log.warn("下行消息处理器缺失: event=connect.downlink action=route status=skipped type={} requestId={}",
                        msgType, messageWrap.getRequestId());
            }
            log.debug("下行消息分发完成: event=connect.downlink action=dispatch status=success type={} requestId={}",
                    msgType, messageWrap.getRequestId());
        } catch (Exception e) {
            log.error("下行消息处理失败: event=connect.downlink action=dispatch status=failed type={} requestId={} reason={}",
                    msgType, messageWrap.getRequestId(), e.getMessage(), e);
            // 不能吞：RabbitMQService 仅在本方法抛异常时 basicNack，否则一律 basicAck。
            // 吞掉会让「手动 ACK + nack」形同虚设——推送失败的消息被静默确认并丢失。
            // 注：上面的畸形消息（反序列化为 null / 未知类型）属不可重试的毒消息，仍走 return → ACK 丢弃。
            throw new IllegalStateException(
                    "下行消息处理失败: type=" + msgType + ", requestId=" + messageWrap.getRequestId(), e);
        }
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
