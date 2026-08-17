package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMCallSignalType;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.rpc.api.live.CallControlAck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CallSignalRouterTest {

    @Mock
    private CallSessionManager callSessionManager;

    @Mock
    private CallAdmissionGuard admissionGuard;

    @Mock
    private CallStartRiskGuard riskGuard;

    @InjectMocks
    private CallSignalRouter router;

    /**
     * 新呼叫（START）：过准入闸 + 风控闸后原样把房间号转交状态机（缺省/口径校验由 start 统一裁决）。
     */
    @Test
    void newCall_passesAdmissionThenStartsSession() {
        when(admissionGuard.rejectReason("10001", "10002")).thenReturn(null);
        when(riskGuard.rejectReason("10001", "10002", "video")).thenReturn(null);
        when(callSessionManager.start(eq("p2p-10001-10002"), eq("10001"), eq("10002"), eq("video"), any()))
                .thenReturn(CallControlAck.ok());

        CallControlAck ack = router.route(video(IMCallSignalType.START_VIDEO_CALL, "p2p-10001-10002"));

        assertThat(ack.isAccepted()).isTrue();
        verify(admissionGuard).rejectReason("10001", "10002");
        verify(riskGuard).rejectReason("10001", "10002", "video");
        verify(callSessionManager).start("p2p-10001-10002", "10001", "10002", "video", "req-1");
    }

    /** 准入被拒：以 REJECTED 码返回，绝不进状态机，也不再问风控。 */
    @Test
    void newCall_rejectedByAdmission_doesNotStartSession() {
        when(admissionGuard.rejectReason("10001", "10002")).thenReturn("对方不是您的好友，无法发起通话");

        CallControlAck ack = router.route(video(IMCallSignalType.START_VIDEO_CALL, null));

        assertThat(ack.isAccepted()).isFalse();
        assertThat(ack.getCode()).isEqualTo(CallControlAck.CODE_REJECTED);
        assertThat(ack.getMessage()).isEqualTo("对方不是您的好友，无法发起通话");
        verifyNoInteractions(riskGuard);
        verify(callSessionManager, never()).start(any(), any(), any(), any(), any());
    }

    /**
     * 过准入闸但被风控闸拒（如 CALL_START 频控命中）：以 REJECTED 码返回，绝不进状态机。
     */
    @Test
    void newCall_rejectedByRisk_doesNotStartSession() {
        when(admissionGuard.rejectReason("10001", "10002")).thenReturn(null);
        when(riskGuard.rejectReason("10001", "10002", "voice")).thenReturn("通话发起过于频繁，请稍后重试");

        CallControlAck ack = router.route(video(IMCallSignalType.START_AUDIO_CALL, "p2p-10001-10002"));

        assertThat(ack.isAccepted()).isFalse();
        assertThat(ack.getCode()).isEqualTo(CallControlAck.CODE_REJECTED);
        assertThat(ack.getMessage()).isEqualTo("通话发起过于频繁，请稍后重试");
        verify(callSessionManager, never()).start(any(), any(), any(), any(), any());
    }

    /** 既有会话控制（如接听）不过准入闸/风控闸，直接进状态机裁决。 */
    @Test
    void existingCallControl_skipsAdmissionAndHitsStateMachine() {
        when(callSessionManager.accept(eq("p2p-10001-10002"), eq("10002"), any()))
                .thenReturn(CallControlAck.ok());

        IMVideoMessage accept = video(IMCallSignalType.ACCEPT, "p2p-10001-10002");
        accept.setFromId("10002");
        CallControlAck ack = router.route(accept);

        assertThat(ack.isAccepted()).isTrue();
        verifyNoInteractions(admissionGuard);
        verifyNoInteractions(riskGuard);
        verify(callSessionManager).accept("p2p-10001-10002", "10002", "req-1");
    }

    private IMVideoMessage video(IMCallSignalType type, String roomId) {
        IMVideoMessage msg = new IMVideoMessage();
        msg.setFromId("10001");
        msg.setToId("10002");
        msg.setRoomId(roomId);
        msg.setType(type.getCode());
        msg.setMessageTempId("req-1");
        return msg;
    }
}
