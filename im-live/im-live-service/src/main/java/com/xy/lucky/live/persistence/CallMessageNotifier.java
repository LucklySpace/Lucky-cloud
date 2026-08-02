package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMCallMediaType;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageReadStatus;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.util.BestEffortExecutor;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 通话结束 → 往会话里落一条通话记录消息（对标微信的"通话时长 03:21 / 已取消"气泡）。
 *
 * <p>职责边界与 {@link CallRecordArchiver} 相同但目的不同：归档写的是 CDR（运营/审计用），
 * 这里写的是<b>用户可见的会话消息</b>。落库/会话视图/下发已由 {@link CallRecordMessageWriter} 用
 * im-database + Leaf + 自持下行发布器直接完成——im-live 不再依赖 im-message，与其平级。
 * 本类只负责"发什么、发给谁"（由通话快照与结果算出消息体与收发方）。</p>
 *
 * <p>同样严格不阻塞信令：在 {@link BestEffortExecutor} 的独立线程执行，失败只告警。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallMessageNotifier {

    private static final short CHAT_TYPE_SINGLE = 1;

    private final CallRecordMessageWriter callRecordMessageWriter;

    private final BestEffortExecutor worker = new BestEffortExecutor("im-live-call-notifier");

    /** 异步下发通话记录消息（每通结束调一次，与归档同一时机；结果由快照反推）。 */
    public void notifyCallEnded(CallSnapshot snapshot) {
        notifyCallEnded(snapshot, null);
    }

    /**
     * 异步下发通话记录消息，结果口径由调用方<b>显式给定</b>——权威状态机（CallSession）在
     * ENDED 转移时直接知道结果，不再经 {@link CallResultResolver} 从离开原因反推。
     * {@code result} 为 null 时回退反推（媒体面兜底路径）。
     */
    public void notifyCallEnded(CallSnapshot snapshot, com.xy.lucky.core.enums.IMCallResult result) {
        if (snapshot != null) {
            worker.submit(() -> doNotify(snapshot, result));
        }
    }

    private void doNotify(CallSnapshot s, com.xy.lucky.core.enums.IMCallResult explicitResult) {
        try {
            String initiatorId = s.initiatorId();
            if (initiatorId == null || initiatorId.isBlank()) {
                log.warn("通话记录消息跳过: event=live.call-message action=notify-ended status=skipped roomId={} reason=initiator_missing",
                        s.roomId());
                return;
            }

            IMessage.CallRecordMessageBody body = new IMessage.CallRecordMessageBody()
                    .setRoomId(s.roomId())
                    .setCallMediaType(mediaType(s.mediaType()).getCode())
                    .setCallResult((explicitResult != null ? explicitResult : CallResultResolver.resolve(s)).getCode())
                    .setDurationSec(s.durationSec())
                    .setInitiatorId(initiatorId);

            if (s.chatType() == CHAT_TYPE_SINGLE) {
                sendSingle(s, initiatorId, body);
            } else {
                sendGroup(s, initiatorId, body);
            }
        } catch (Exception e) {
            // 消息模块不可用不能影响通话本身，只告警
            log.warn("通话记录消息下发失败: event=live.call-message action=notify-ended status=degraded roomId={} reason={}",
                    s.roomId(), e.getMessage(), e);
        }
    }

    /** 单聊：对端取自会话参与者（权威，不解析房间号），以发起人视角发一条消息（收发双方会话里都会出现这条记录）。 */
    private void sendSingle(CallSnapshot s, String initiatorId, IMessage.CallRecordMessageBody body) {
        String peerId = s.participantIds() == null ? null : s.participantIds().stream()
                .filter(id -> id != null && !id.equals(initiatorId))
                .findFirst().orElse(null);
        if (peerId == null) {
            log.warn("通话记录消息跳过: event=live.call-message action=write-single status=skipped roomId={} initiatorId={} reason=peer_missing",
                    s.roomId(), initiatorId);
            return;
        }
        IMSingleMessage message = IMSingleMessage.builder()
                .fromId(initiatorId)
                .toId(peerId)
                .messageType(IMessageType.SINGLE_MESSAGE.getCode())
                .messageContentType(IMessageContentType.CALL_RECORD.getCode())
                .messageTime(Instant.now().toEpochMilli())
                .readStatus(IMessageReadStatus.UNREAD.getCode())
                .messageBody(body)
                .build();
        callRecordMessageWriter.writeSingle(message);
    }

    /** 群聊：房间号是 {@code call-group-<groupId>-<uuid>}（兼容历史裸 groupId），定位出群 ID，往群里发一条记录。 */
    private void sendGroup(CallSnapshot s, String initiatorId, IMessage.CallRecordMessageBody body) {
        String groupId = Constants.groupIdOf(s.roomId());
        IMGroupMessage message = IMGroupMessage.builder()
                .fromId(initiatorId)
                .groupId(groupId)
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageContentType(IMessageContentType.CALL_RECORD.getCode())
                .messageTime(Instant.now().toEpochMilli())
                .readStatus(IMessageReadStatus.UNREAD.getCode())
                .messageBody(body)
                .build();
        callRecordMessageWriter.writeGroup(message);
    }

    private IMCallMediaType mediaType(String mediaType) {
        return "voice".equalsIgnoreCase(mediaType) ? IMCallMediaType.VOICE : IMCallMediaType.VIDEO;
    }

    @PreDestroy
    void shutdown() {
        worker.shutdown();
    }
}
