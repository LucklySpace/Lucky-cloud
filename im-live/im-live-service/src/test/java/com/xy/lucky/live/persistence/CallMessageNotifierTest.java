package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMCallResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 通话结果推导冒烟——通话记录气泡的「已完成/取消/拒绝/超时/异常」口径全靠它，推错了双方看到的话就反了。
 * 对端不再从房间号解析（改取会话参与者），故无需单测。
 */
class CallMessageNotifierTest {

    /** 结果推导已抽为 {@link CallResultResolver}（纯函数）；细粒度口径见 CallResultResolverTest，这里保留冒烟。 */
    private IMCallResult resolve(CallSnapshot snapshot) {
        return CallResultResolver.resolve(snapshot);
    }

    private CallSnapshot snapshot(int peak, String initiatorId, String initiatorLeaveReason) {
        LocalDateTime now = LocalDateTime.now();
        List<CallSnapshot.Participant> participants = List.of(
                new CallSnapshot.Participant(initiatorId, now, now, 0, initiatorLeaveReason));
        return new CallSnapshot("p2p-10001-10002", "livekit", (short) 1, "video", initiatorId,
                List.of(initiatorId), peak, now, now, 0, (short) 1, participants);
    }

    @Test
    @DisplayName("有第二人进过房间即视为已接通，无论离开原因")
    void completedWhenPeerJoined() {
        assertEquals(IMCallResult.COMPLETED, resolve(snapshot(2, "10001", "hangup")));
    }

    @Test
    @DisplayName("未接通时按客户端上报的离开原因区分：取消 / 拒绝 / 超时 / 断线")
    void resolvesUnansweredByLeaveReason() {
        assertEquals(IMCallResult.CANCELED, resolve(snapshot(1, "10001", "cancel")));
        assertEquals(IMCallResult.REJECTED, resolve(snapshot(1, "10001", "reject")));
        assertEquals(IMCallResult.NO_ANSWER, resolve(snapshot(1, "10001", "timeout")));
        // 主叫没人接时自己挂断，等价于取消
        assertEquals(IMCallResult.CANCELED, resolve(snapshot(1, "10001", "hangup")));
        // 接通前断线 = 异常结束（旧实现误归为无人接听，已按 IMCallResult.FAILED 的定义修正）
        assertEquals(IMCallResult.FAILED, resolve(snapshot(1, "10001", "disconnect")));
    }
}
