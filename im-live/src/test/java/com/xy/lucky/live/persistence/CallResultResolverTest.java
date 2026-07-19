package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMCallResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 通话结果推导的口径回归。覆盖此前「只看主叫、角色串位」会误判的场景：
 * 振铃未接被记成已取消、断线被记成无人接听、被叫拒接的原因丢失等。
 */
class CallResultResolverTest {

    private static final String CALLER = "10001";
    private static final String CALLEE = "10002";

    /** 有第 2 人进过房间（peak≥2）→ 已接通，无论各自带什么离开原因。 */
    @Test
    void peakReachedTwo_isCompleted() {
        CallSnapshot s = snapshot(2, CALLER, participant(CALLER, "hangup"), participant(CALLEE, "hangup"));
        assertEquals(IMCallResult.COMPLETED, CallResultResolver.resolve(s));
    }

    /** 主叫在对方接听前主动取消 → 已取消。 */
    @Test
    void callerCancel_isCanceled() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "cancel"));
        assertEquals(IMCallResult.CANCELED, CallResultResolver.resolve(s));
    }

    /** 主叫在无人接时挂断（等价取消）→ 已取消。 */
    @Test
    void callerHangupBeforeAnswer_isCanceled() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "hangup"));
        assertEquals(IMCallResult.CANCELED, CallResultResolver.resolve(s));
    }

    /** 被叫拒接（主叫镜像 reject 离开）→ 被叫拒绝。 */
    @Test
    void reject_isRejected() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "reject"));
        assertEquals(IMCallResult.REJECTED, CallResultResolver.resolve(s));
    }

    /** 振铃超时无人接（客户端上报 timeout）→ 无人接听。此前会被误判成已取消。 */
    @Test
    void ringTimeout_isNoAnswer() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "timeout"));
        assertEquals(IMCallResult.NO_ANSWER, CallResultResolver.resolve(s));
    }

    /** 接通前断线 → 异常结束（FAILED）。此前会被误判成无人接听。 */
    @Test
    void disconnectBeforeAnswer_isFailed() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "disconnect"));
        assertEquals(IMCallResult.FAILED, CallResultResolver.resolve(s));
    }

    /** 只有 normal/未知原因、没接通 → 保守记为无人接听。 */
    @Test
    void normalOrUnknown_isNoAnswer() {
        assertEquals(IMCallResult.NO_ANSWER, CallResultResolver.resolve(snapshot(1, CALLER, participant(CALLER, "normal"))));
        assertEquals(IMCallResult.NO_ANSWER, CallResultResolver.resolve(snapshot(1, CALLER, participant(CALLER, "???"))));
        assertEquals(IMCallResult.NO_ANSWER, CallResultResolver.resolve(snapshot(1, CALLER, participant(CALLER, null))));
    }

    /** reject 出现在任一参与者身上都应判为拒绝（角色无关、不只看主叫）。 */
    @Test
    void rejectOnAnyParticipant_wins() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "cancel"), participant(CALLEE, "reject"));
        assertEquals(IMCallResult.REJECTED, CallResultResolver.resolve(s));
    }

    /** 断线优先级高于无人接听（异常比未接更该被标记）。 */
    @Test
    void disconnectBeatsTimeout() {
        CallSnapshot s = snapshot(1, CALLER, participant(CALLER, "timeout"), participant(CALLEE, "disconnect"));
        assertEquals(IMCallResult.FAILED, CallResultResolver.resolve(s));
    }

    /** null 快照 → 异常结束，不抛异常。 */
    @Test
    void nullSnapshot_isFailed() {
        assertEquals(IMCallResult.FAILED, CallResultResolver.resolve(null));
    }

    // ---------- helpers ----------

    private static CallSnapshot.Participant participant(String userId, String reason) {
        LocalDateTime now = LocalDateTime.now();
        return new CallSnapshot.Participant(userId, now, now, 0, reason);
    }

    private static CallSnapshot snapshot(int peak, String initiatorId, CallSnapshot.Participant... parts) {
        List<CallSnapshot.Participant> participants = new ArrayList<>(List.of(parts));
        List<String> ids = new ArrayList<>();
        for (CallSnapshot.Participant p : parts) {
            ids.add(p.userId());
        }
        LocalDateTime now = LocalDateTime.now();
        return new CallSnapshot(
                "p2p-10001-10002", "livekit", (short) 1, "video", initiatorId,
                ids, peak, now, now, 0, (short) (peak >= 2 ? 0 : 1), participants);
    }
}
