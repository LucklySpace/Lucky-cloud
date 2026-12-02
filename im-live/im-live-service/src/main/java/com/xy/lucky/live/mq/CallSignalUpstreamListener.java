package com.xy.lucky.live.mq;

import com.xy.lucky.core.enums.IMCallSignalType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.live.call.CallSignalRouter;
import com.xy.lucky.rpc.api.live.CallControlAck;
import com.xy.lucky.utils.json.JacksonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;
import java.util.Optional;

/**
 * 消费 connect <b>直投</b>上来的呼叫信令（{@code VIDEO_MESSAGE}），交由 {@link CallSignalRouter} 裁决。
 *
 * <p>im-live 与 im-message 平级：connect 把呼叫类按 {@code IM-LIVE} 路由键投到本队列，消息类按
 * {@code IM-MESSAGE} 投到 message，互不中转。{@code fromId} 取自上行 metadata（connect 以连接身份
 * 回填、不可伪造）。新呼叫被准入闸/状态机拒绝时（REJECTED/BUSY/FORBIDDEN 等），直接经 {@link LiveDownlinkPublisher}
 * 回推 {@code SEND_FAILED} 给主叫（弥补异步链路缺失的同步错误反馈）；既有会话的正常竞态拒绝（如 cancel 撞已接听）
 * 保持静默，由 call.state 收敛。</p>
 *
 * <p>手动 ACK：解码/裁决异常也 ack（丢弃毒消息），呼叫信令过期即无意义，不入死信不重投。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallSignalUpstreamListener {

    private final CallSignalRouter callSignalRouter;
    private final LiveDownlinkPublisher downlinkPublisher;
    private final com.xy.lucky.live.call.CallSessionManager callSessionManager;

    void handle(String body) {
        IMessageWrap<Object> wrap = JacksonUtils.parseObject(body, IMessageWrap.class);
        if (wrap == null || wrap.getCode() == null) {
            log.warn("上行呼叫信令解析失败: event=call.signal action=parse status=failed payloadSize={} reason=empty_wrap_or_code",
                    payloadSize(body));
            return;
        }
        // 媒体在房事件(im-live 自产自销的回环,key=roomId 与控制信令同分区保序;见 CallMediaEventBus)
        if (wrap.getCode() == com.xy.lucky.live.call.CallMediaEventBus.CODE_MEDIA_JOINED
                || wrap.getCode() == com.xy.lucky.live.call.CallMediaEventBus.CODE_MEDIA_LEFT) {
            handleMediaEvent(wrap);
            return;
        }
        if (!IMessageType.VIDEO_MESSAGE.getCode().equals(wrap.getCode())) {
            // 本队列只应收到呼叫类；其余类型是路由错配，忽略
            log.warn("上行呼叫信令类型不匹配: event=call.signal action=ignore status=skipped code={} requestId={}",
                    wrap.getCode(), wrap.getRequestId());
            return;
        }
        IMVideoMessage msg = JacksonUtils.parseObject(wrap.getData(), IMVideoMessage.class);
        if (msg == null) {
            log.warn("上行呼叫信令体解析失败: event=call.signal action=parse status=failed requestId={} code={}",
                    wrap.getRequestId(), wrap.getCode());
            return;
        }
        // fromId 以连接身份为准，不信任消息体自带值
        String fromId = fromIdOf(wrap);
        if (StringUtils.hasText(fromId)) {
            msg.setFromId(fromId);
        }

        CallControlAck ack = callSignalRouter.route(msg);
        // 准入拒绝(REJECTED)、以及 START 被状态机以任何码拒绝(BUSY/FORBIDDEN 等)都要回推：
        // 新呼叫没建起会话就没有 call.state 帧可收敛，不回推主叫端只能等本地超时。
        // 既有会话控制(accept/cancel 等)的拒绝属正常竞态，仍静默、由 call.state 收敛。
        if (ack != null && !ack.isAccepted()
                && (CallControlAck.CODE_REJECTED.equals(ack.getCode()) || isStart(msg))) {
            notifyCallerRejected(msg, ack.getMessage());
        }
    }

    private static boolean isStart(IMVideoMessage msg) {
        IMCallSignalType signal = IMCallSignalType.fromCode(msg.getType());
        return signal == IMCallSignalType.START_AUDIO_CALL || signal == IMCallSignalType.START_VIDEO_CALL;
    }

    /** 准入拒绝回推 SEND_FAILED：与 im-message 旧口径同结构（requestId+originalCode+reason），主叫按 requestId reject。 */
    private void notifyCallerRejected(IMVideoMessage msg, String reason) {
        String requestId = StringUtils.hasText(msg.getMessageTempId()) ? msg.getMessageTempId() : msg.getMessageId();
        if (!StringUtils.hasText(msg.getFromId())) {
            return;
        }
        try {
            downlinkPublisher.push(IMessageType.SEND_FAILED.getCode(),
                    new CallSignalFailure(requestId, IMessageType.VIDEO_MESSAGE.getCode(), reason, System.currentTimeMillis()),
                    msg.getFromId());
        } catch (Exception e) {
            log.warn("回推通话失败信令异常: event=call.signal action=push-failed status=failed requestId={} fromId={} reason={}",
                    requestId, msg.getFromId(), e.getMessage(), e);
        }
    }

    private String fromIdOf(IMessageWrap<Object> wrap) {
        Map<String, String> metadata = wrap.getMetadata();
        if (metadata == null) {
            return null;
        }
        return Optional.ofNullable(metadata.get("fromId")).orElseGet(() -> metadata.get("fromUserId"));
    }

    /** 通话发起失败回执体（结构对齐 im-message SendFailureNotice，客户端复用同一 SEND_FAILED 处理）。 */
    record CallSignalFailure(String requestId, Integer originalCode, String reason, Long timestamp)
            implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** 媒体在房事件:直接进本实例状态机(能消费到即本实例是该 roomId 的分区 owner)。 */
    private void handleMediaEvent(IMessageWrap<Object> wrap) {
        java.util.Map<?, ?> data = wrap.getData() instanceof java.util.Map<?, ?> m ? m : null;
        if (data == null) {
            log.warn("媒体回环事件缺少数据: event=call.media action=ignore status=skipped code={} requestId={}",
                    wrap.getCode(), wrap.getRequestId());
            return;
        }
        String roomId = String.valueOf(data.get("roomId"));
        String userId = String.valueOf(data.get("userId"));
        if (com.xy.lucky.live.call.CallMediaEventBus.CODE_MEDIA_JOINED == wrap.getCode()) {
            callSessionManager.onMediaJoined(roomId, userId);
        } else {
            Object reason = data.get("reason");
            callSessionManager.onMediaLeft(roomId, userId, reason == null ? null : String.valueOf(reason));
        }
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
