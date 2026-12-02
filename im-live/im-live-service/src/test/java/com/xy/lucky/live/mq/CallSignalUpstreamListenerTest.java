package com.xy.lucky.live.mq;

import com.xy.lucky.core.enums.IMCallSignalType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.live.call.CallSessionManager;
import com.xy.lucky.live.call.CallSignalRouter;
import com.xy.lucky.rpc.api.live.CallControlAck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 上行呼叫信令监听器的「拒绝回推」口径：新呼叫(START)被任何码拒绝都要给主叫 SEND_FAILED，
 * 既有会话控制的竞态拒绝保持静默。
 */
@ExtendWith(MockitoExtension.class)
class CallSignalUpstreamListenerTest {

    @Mock
    private CallSignalRouter callSignalRouter;
    @Mock
    private LiveDownlinkPublisher downlinkPublisher;
    @Mock
    private CallSessionManager callSessionManager;

    @InjectMocks
    private CallSignalUpstreamListener listener;

    private static String upstream(IMCallSignalType signal) {
        return "{\"code\":" + IMessageType.VIDEO_MESSAGE.getCode() + ",\"requestId\":\"req-1\","
                + "\"metadata\":{\"fromId\":\"10001\"},"
                + "\"data\":{\"type\":" + signal.getCode() + ",\"toId\":\"10002\","
                + "\"roomId\":\"call-p2p-video-abc\",\"messageTempId\":\"tmp-1\"}}";
    }

    /** START 被状态机以 BUSY 拒绝（未建会话、无 call.state 可收敛）：必须回推 SEND_FAILED 给主叫。 */
    @Test
    void startRejectedWithBusy_pushesSendFailedToCaller() {
        when(callSignalRouter.route(any(IMVideoMessage.class)))
                .thenReturn(CallControlAck.rejected(CallControlAck.CODE_BUSY, "您已在通话中"));

        listener.handle(upstream(IMCallSignalType.START_VIDEO_CALL));

        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(downlinkPublisher).push(eq(IMessageType.SEND_FAILED.getCode()), body.capture(), eq("10001"));
        assertThat(body.getValue()).isInstanceOf(CallSignalUpstreamListener.CallSignalFailure.class);
        CallSignalUpstreamListener.CallSignalFailure failure = (CallSignalUpstreamListener.CallSignalFailure) body.getValue();
        assertThat(failure.requestId()).isEqualTo("tmp-1");
        assertThat(failure.reason()).isEqualTo("您已在通话中");
        assertThat(failure.originalCode()).isEqualTo(IMessageType.VIDEO_MESSAGE.getCode());
    }

    /** START 被 FORBIDDEN 拒绝（房间号不合法/参与者不合法）同样回推。 */
    @Test
    void startRejectedWithForbidden_pushesSendFailedToCaller() {
        when(callSignalRouter.route(any(IMVideoMessage.class)))
                .thenReturn(CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "房间号不合法"));

        listener.handle(upstream(IMCallSignalType.START_AUDIO_CALL));

        verify(downlinkPublisher).push(eq(IMessageType.SEND_FAILED.getCode()), any(), eq("10001"));
    }

    /** 准入闸 REJECTED（既有口径）仍回推。 */
    @Test
    void admissionRejected_pushesSendFailedToCaller() {
        when(callSignalRouter.route(any(IMVideoMessage.class)))
                .thenReturn(CallControlAck.rejected(CallControlAck.CODE_REJECTED, "对方不是您的好友，无法发起通话"));

        listener.handle(upstream(IMCallSignalType.START_VIDEO_CALL));

        verify(downlinkPublisher).push(eq(IMessageType.SEND_FAILED.getCode()), any(), eq("10001"));
    }

    /** 既有会话控制（accept 撞 ended 等）的拒绝属正常竞态：静默，由 call.state 收敛，不回推。 */
    @Test
    void nonStartRejected_staysSilent() {
        when(callSignalRouter.route(any(IMVideoMessage.class)))
                .thenReturn(CallControlAck.rejected(CallControlAck.CODE_ENDED, "会话已结束"));

        listener.handle(upstream(IMCallSignalType.ACCEPT));

        verify(downlinkPublisher, never()).push(any(), any(), any());
    }

    /** 受理成功不回推。 */
    @Test
    void accepted_noPush() {
        when(callSignalRouter.route(any(IMVideoMessage.class))).thenReturn(CallControlAck.ok());

        listener.handle(upstream(IMCallSignalType.START_VIDEO_CALL));

        verify(downlinkPublisher, never()).push(any(), any(), any());
    }
}
