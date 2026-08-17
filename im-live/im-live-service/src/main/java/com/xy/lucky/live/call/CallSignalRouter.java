package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMCallSignalType;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.rpc.api.live.CallControlAck;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 呼叫信令入口（进程内）：把 connect 直投上来的通话意图裁决到 {@link CallSessionManager} 权威状态机。
 *
 * <p>信令直连 im-live 后，这层取代旧的 im-message {@code CallIntentRouter}：不再经 Dubbo，
 * 与状态机同进程直调。新呼叫（START）先过 {@link CallAdmissionGuard} 准入（封禁/关系/禁言），
 * 被拒时以 {@link CallControlAck#CODE_REJECTED} 返回，由上行监听器回推 SEND_FAILED 给主叫；
 * 既有会话控制（接听/拒绝/取消/挂断/同步/切语音）直接进状态机，由其裁决参与者与状态。</p>
 *
 * <p>{@code fromId} 已由 connect 以连接身份回填、不可伪造；无上行控制语义的子信令一律忽略。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallSignalRouter {

    private final CallSessionManager callSessionManager;
    private final CallAdmissionGuard admissionGuard;
    private final CallStartRiskGuard riskGuard;

    /**
     * 裁决一条上行通话信令。
     *
     * @return 状态机受理结果；{@code null} 表示该子信令无上行控制语义、已忽略
     */
    public CallControlAck route(IMVideoMessage msg) {
        IMCallSignalType signal = IMCallSignalType.fromCode(msg.getType());
        if (signal == null) {
            log.warn("忽略未知通话信令: type={}, roomId={}, from={}", msg.getType(), msg.getRoomId(), msg.getFromId());
            return null;
        }
        String actorId = msg.getFromId();
        String roomId = msg.getRoomId();
        // 控制信令不落消息库、不占业务消息号；客户端 requestId 优先，旧端回退 messageId。
        String requestId = StringUtils.hasText(msg.getMessageTempId()) ? msg.getMessageTempId() : msg.getMessageId();

        return switch (signal) {
            case START_AUDIO_CALL -> startCall(roomId, actorId, msg.getToId(), "voice", requestId);
            case START_VIDEO_CALL -> startCall(roomId, actorId, msg.getToId(), "video", requestId);
            case RINGING -> callSessionManager.ringing(roomId, actorId, requestId);
            case ACCEPT -> callSessionManager.accept(roomId, actorId, requestId);
            case REJECT -> callSessionManager.reject(roomId, actorId, requestId);
            case CANCEL -> callSessionManager.cancel(roomId, actorId, requestId);
            case HANGUP -> callSessionManager.hangup(roomId, actorId, false, requestId);
            case FAILED -> callSessionManager.hangup(roomId, actorId, true, requestId);
            case STATE_SYNC -> callSessionManager.syncState(roomId, actorId, requestId);
            case SWITCH_TO_VOICE -> callSessionManager.switchToVoice(roomId, actorId, requestId);
            // candidate 是 provider 模式下的死码；OFFLINE/CALL_STATE 是下行语义，不该上行——一律忽略
            case CANDIDATE, OFFLINE, CALL_STATE -> null;
        };
    }

    /**
     * 发起：先准入，再过风控，最后进状态机。准入 / 风控拒绝均以 REJECTED 码返回（区别于正常竞态）。
     * 房间号缺省/口径校验统一由状态机 start 裁决。
     */
    private CallControlAck startCall(String roomId, String callerId, String calleeId, String mediaType, String requestId) {
        String reject = admissionGuard.rejectReason(callerId, calleeId);
        if (reject != null) {
            log.info("通话发起被准入闸拒绝: from={}, to={}, reason={}, requestId={}", callerId, calleeId, reject, requestId);
            return CallControlAck.rejected(CallControlAck.CODE_REJECTED, reject);
        }
        String riskReject = riskGuard.rejectReason(callerId, calleeId, mediaType);
        if (riskReject != null) {
            log.info("通话发起被风控闸拒绝: from={}, to={}, reason={}, requestId={}", callerId, calleeId, riskReject, requestId);
            return CallControlAck.rejected(CallControlAck.CODE_REJECTED, riskReject);
        }
        return callSessionManager.start(roomId, callerId, calleeId, mediaType, requestId);
    }
}
