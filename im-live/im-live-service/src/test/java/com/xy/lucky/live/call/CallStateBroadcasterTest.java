package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMCallState;
import com.xy.lucky.live.mq.LiveDownlinkPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CallStateBroadcasterTest {

    @Mock
    private LiveDownlinkPublisher downlinkPublisher;

    private AutoCloseable mocks;
    private CallStateBroadcaster broadcaster;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        broadcaster = new CallStateBroadcaster(downlinkPublisher);
        ReflectionTestUtils.setField(broadcaster, "maxAttempts", 3);
        ReflectionTestUtils.setField(broadcaster, "retryDelayMs", 10L);
    }

    @AfterEach
    void tearDown() throws Exception {
        broadcaster.shutdown();
        mocks.close();
    }

    @Test
    void transientFailure_retriesSameFrameUntilSuccess() {
        IMCallState frame = frame();
        when(downlinkPublisher.push(IMessageType.VIDEO_MESSAGE.getCode(), frame, "10002"))
                .thenThrow(new RuntimeException("temporary"))
                .thenReturn(true);

        broadcaster.send("10002", frame);

        verify(downlinkPublisher, timeout(1_000).times(2))
                .push(IMessageType.VIDEO_MESSAGE.getCode(), frame, "10002");
    }

    @Test
    void permanentFailure_stopsAtConfiguredAttemptLimit() {
        IMCallState frame = frame();
        when(downlinkPublisher.push(IMessageType.VIDEO_MESSAGE.getCode(), frame, "10002"))
                .thenThrow(new RuntimeException("down"));

        broadcaster.send("10002", frame);

        verify(downlinkPublisher, timeout(1_000).times(3))
                .push(IMessageType.VIDEO_MESSAGE.getCode(), frame, "10002");
    }

    @Test
    void offlineTarget_isNotRetried() {
        IMCallState frame = frame();
        // 不在线：push 返回 false 且不抛异常，广播器不应触发有界重试
        when(downlinkPublisher.push(IMessageType.VIDEO_MESSAGE.getCode(), frame, "10002"))
                .thenReturn(false);

        broadcaster.send("10002", frame);

        verify(downlinkPublisher, timeout(500).times(1))
                .push(IMessageType.VIDEO_MESSAGE.getCode(), frame, "10002");
    }

    private IMCallState frame() {
        return IMCallState.builder()
                .roomId("p2p-10001-10002")
                .callId("call-1")
                .seq(1L)
                .sessionState("INVITING")
                .initiatorId("10001")
                .mediaType("video")
                .build();
    }
}
