package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMCallMediaType;
import com.xy.lucky.core.enums.IMCallResult;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageReadStatus;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.live.constant.Constants;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import com.xy.lucky.rpc.api.message.MessageDubboService;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * 通话结束 → 往会话里落一条通话记录消息（对标微信的"通话时长 03:21 / 已取消"气泡）。
 *
 * <p>职责边界与 {@link CallRecordArchiver} 相同但目的不同：归档写的是 CDR（运营/审计用），
 * 这里写的是<b>用户可见的会话消息</b>，因此走消息模块的 {@link MessageDubboService}
 * ——发送/落库/推送/离线补投这些能力都内聚在消息模块，im-live 只负责"发什么、发给谁"。</p>
 *
 * <p>同样严格不阻塞信令：独立线程池执行，失败只告警。</p>
 */
@Slf4j
@Component
public class CallMessageNotifier {

    /** 客户端 leave 报文里的原因（与 lucky-client 的 CallLeaveReason 逐字对齐）。 */
    private static final String REASON_CANCEL = "cancel";
    private static final String REASON_REJECT = "reject";
    private static final String REASON_TIMEOUT = "timeout";

    private static final short CHAT_TYPE_SINGLE = 1;

    @DubboReference
    private MessageDubboService messageDubboService;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(daemon("im-live-call-notifier"));

    /** 异步下发通话记录消息（每通结束调一次，与归档同一时机）。 */
    public void notifyCallEnded(CallSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        try {
            executor.submit(() -> doNotify(snapshot));
        } catch (Exception e) {
            log.warn("提交通话记录消息任务失败: roomId={}", snapshot.roomId(), e);
        }
    }

    private void doNotify(CallSnapshot s) {
        try {
            String initiatorId = s.initiatorId();
            if (initiatorId == null || initiatorId.isBlank()) {
                log.warn("通话缺少发起人，跳过通话记录消息: roomId={}", s.roomId());
                return;
            }

            IMessage.CallRecordMessageBody body = new IMessage.CallRecordMessageBody()
                    .setRoomId(s.roomId())
                    .setCallMediaType(mediaType(s.mediaType()).getCode())
                    .setCallResult(resolveResult(s).getCode())
                    .setDurationSec(s.durationSec())
                    .setInitiatorId(initiatorId);

            if (s.chatType() == CHAT_TYPE_SINGLE) {
                sendSingle(s, initiatorId, body);
            } else {
                sendGroup(s, initiatorId, body);
            }
        } catch (Exception e) {
            // 消息模块不可用不能影响通话本身，只告警
            log.warn("下发通话记录消息失败（不影响通话）: roomId={}, err={}", s.roomId(), e.getMessage());
        }
    }

    /** 单聊：从 p2p 房间号还原双方，以发起人视角发一条消息（收发双方会话里都会出现这条记录）。 */
    private void sendSingle(CallSnapshot s, String initiatorId, IMessage.CallRecordMessageBody body) {
        String peerId = peerOf(s.roomId(), initiatorId);
        if (peerId == null) {
            log.warn("无法从房间号解析对端，跳过通话记录消息: roomId={}, initiator={}", s.roomId(), initiatorId);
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
        messageDubboService.sendSingleMessage(message);
        log.info("通话记录消息已下发(单聊): roomId={}, from={}, to={}, result={}, durationSec={}",
                s.roomId(), initiatorId, peerId, body.getCallResult(), body.getDurationSec());
    }

    /** 群聊：房间号即群 ID，往群里发一条记录。 */
    private void sendGroup(CallSnapshot s, String initiatorId, IMessage.CallRecordMessageBody body) {
        IMGroupMessage message = IMGroupMessage.builder()
                .fromId(initiatorId)
                .groupId(s.roomId())
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageContentType(IMessageContentType.CALL_RECORD.getCode())
                .messageTime(Instant.now().toEpochMilli())
                .readStatus(IMessageReadStatus.UNREAD.getCode())
                .messageBody(body)
                .build();
        messageDubboService.sendGroupMessage(message);
        log.info("通话记录消息已下发(群聊): roomId={}, from={}, result={}, durationSec={}",
                s.roomId(), initiatorId, body.getCallResult(), body.getDurationSec());
    }

    /**
     * 通话结果。
     *
     * <p>有第 2 个人进过房间就是接通了；没接通时，服务端自己分不清是主叫取消还是被叫拒接，
     * 只能看客户端在 leave 报文里带的原因（见 {@link com.xy.lucky.live.entity.Message#getReason()}）。</p>
     */
    private IMCallResult resolveResult(CallSnapshot s) {
        if (s.peakParticipantCount() >= 2) {
            return IMCallResult.COMPLETED;
        }
        String reason = leaveReasonOf(s, s.initiatorId());
        if (REASON_REJECT.equals(reason)) {
            return IMCallResult.REJECTED;
        }
        if (REASON_TIMEOUT.equals(reason)) {
            return IMCallResult.NO_ANSWER;
        }
        if (REASON_CANCEL.equals(reason)) {
            return IMCallResult.CANCELED;
        }
        // 主叫自己正常挂断（还没人接）也算取消；断线/超时等归为无人接听
        return Constants.REASON_HANGUP.equals(reason) ? IMCallResult.CANCELED : IMCallResult.NO_ANSWER;
    }

    private String leaveReasonOf(CallSnapshot s, String userId) {
        List<CallSnapshot.Participant> participants = s.participants();
        if (participants == null || userId == null) {
            return null;
        }
        return participants.stream()
                .filter(p -> userId.equals(p.userId()))
                .map(CallSnapshot.Participant::leaveReason)
                .findFirst()
                .orElse(null);
    }

    private IMCallMediaType mediaType(String mediaType) {
        return "voice".equalsIgnoreCase(mediaType) ? IMCallMediaType.VOICE : IMCallMediaType.VIDEO;
    }

    /** 1:1 房间号口径 p2p-<两 id 字典序>（与客户端 buildP2PRoomId、im-message p2pRoomId 一致）。 */
    private String peerOf(String roomId, String selfId) {
        if (roomId == null || !roomId.startsWith("p2p-")) {
            return null;
        }
        String[] ids = roomId.substring("p2p-".length()).split("-");
        if (ids.length != 2) {
            return null;
        }
        if (selfId.equals(ids[0])) {
            return ids[1];
        }
        return selfId.equals(ids[1]) ? ids[0] : null;
    }

    private ThreadFactory daemon(String name) {
        return runnable -> {
            Thread t = new Thread(runnable, name);
            t.setDaemon(true);
            return t;
        };
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
