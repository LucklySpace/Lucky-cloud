package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMCallResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 通话结果推导与对端解析——通话记录气泡的文案全靠这两个，推错了主叫/被叫看到的话就反了。
 */
class CallMessageNotifierTest {

    private final CallMessageNotifier notifier = new CallMessageNotifier();

    private CallSnapshot snapshot(int peak, String initiatorId, String initiatorLeaveReason) {
        LocalDateTime now = LocalDateTime.now();
        List<CallSnapshot.Participant> participants = List.of(
                new CallSnapshot.Participant(initiatorId, now, now, 0, initiatorLeaveReason));
        return new CallSnapshot("p2p-10001-10002", "livekit", (short) 1, "video", initiatorId,
                List.of(initiatorId), peak, now, now, 0, (short) 1, participants);
    }

    private IMCallResult resolve(CallSnapshot snapshot) throws Exception {
        Method m = CallMessageNotifier.class.getDeclaredMethod("resolveResult", CallSnapshot.class);
        m.setAccessible(true);
        return (IMCallResult) m.invoke(notifier, snapshot);
    }

    private String peerOf(String roomId, String selfId) throws Exception {
        Method m = CallMessageNotifier.class.getDeclaredMethod("peerOf", String.class, String.class);
        m.setAccessible(true);
        return (String) m.invoke(notifier, roomId, selfId);
    }

    @Test
    @DisplayName("有第二人进过房间即视为已接通，无论离开原因")
    void completedWhenPeerJoined() throws Exception {
        assertEquals(IMCallResult.COMPLETED, resolve(snapshot(2, "10001", "hangup")));
    }

    @Test
    @DisplayName("未接通时按客户端上报的离开原因区分：取消 / 拒绝 / 超时")
    void resolvesUnansweredByLeaveReason() throws Exception {
        assertEquals(IMCallResult.CANCELED, resolve(snapshot(1, "10001", "cancel")));
        assertEquals(IMCallResult.REJECTED, resolve(snapshot(1, "10001", "reject")));
        assertEquals(IMCallResult.NO_ANSWER, resolve(snapshot(1, "10001", "timeout")));
        // 主叫没人接时自己挂断，等价于取消
        assertEquals(IMCallResult.CANCELED, resolve(snapshot(1, "10001", "hangup")));
        // 断线等未知原因归为无人接听
        assertEquals(IMCallResult.NO_ANSWER, resolve(snapshot(1, "10001", "disconnect")));
    }

    @Test
    @DisplayName("从 p2p 房间号解析对端；房间号不合口径时返回 null 而不是猜")
    void resolvesPeerFromRoomId() throws Exception {
        assertEquals("10002", peerOf("p2p-10001-10002", "10001"));
        assertEquals("10001", peerOf("p2p-10001-10002", "10002"));
        assertNull(peerOf("p2p-10001-10002", "99999"));
        assertNull(peerOf("677233019341242368", "10001"));
    }
}
