package com.xy.lucky.live.room;

import com.xy.lucky.live.media.MediaSessionService;
import com.xy.lucky.live.persistence.CallMessageNotifier;
import com.xy.lucky.live.persistence.CallRecordArchiver;
import com.xy.lucky.live.persistence.CallSnapshot;
import io.netty.channel.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 房间生命周期与通话记录（CDR）组装。归档器被 mock，断言房间清空时被调用一次且快照字段正确。
 */
@ExtendWith(MockitoExtension.class)
class CallRoomManagerTest {

    @Mock
    private MediaSessionService mediaSessionService;

    @Mock
    private CallRecordArchiver archiver;

    /** 通话结束时除归档外还会下发会话记录消息；这里只需保证它被调用且不影响房间生命周期。 */
    @Mock
    private CallMessageNotifier callMessageNotifier;

    @InjectMocks
    private CallRoomManager manager;

    @BeforeEach
    void setUp() {
        lenient().when(mediaSessionService.activeProvider()).thenReturn("livekit");
    }

    private Channel channel() {
        return mock(Channel.class);
    }

    private CallSnapshot captureArchive() {
        ArgumentCaptor<CallSnapshot> captor = ArgumentCaptor.forClass(CallSnapshot.class);
        verify(archiver).archive(captor.capture());
        return captor.getValue();
    }

    @Test
    void oneToOneCompletedCallArchivesOnRoomClose() {
        String room = "p2p-10001-10002";
        manager.join(room, "10001", channel(), null, "video");
        manager.join(room, "10002", channel(), null, "video");

        manager.leave(room, "10001", CallRoomManager.REASON_NORMAL);
        // 仍有 1 人，未关闭
        verify(archiver, never()).archive(org.mockito.ArgumentMatchers.any());

        manager.leave(room, "10002", CallRoomManager.REASON_NORMAL);

        CallSnapshot s = captureArchive();
        assertThat(s.roomId()).isEqualTo(room);
        assertThat(s.provider()).isEqualTo("livekit");
        assertThat(s.chatType()).isEqualTo((short) 1); // p2p → 单聊
        assertThat(s.status()).isEqualTo((short) 0);    // 有 2 人 → 已完成
        assertThat(s.initiatorId()).isEqualTo("10001");
        assertThat(s.peakParticipantCount()).isEqualTo(2);
        assertThat(s.participantIds()).containsExactlyInAnyOrder("10001", "10002");
        assertThat(s.participants()).hasSize(2);
    }

    @Test
    void oneToOneNoAnswerWhenPeerNeverJoined() {
        String room = "p2p-10001-10002";
        manager.join(room, "10001", channel(), null, "video");
        manager.leave(room, "10001", CallRoomManager.REASON_NORMAL);

        CallSnapshot s = captureArchive();
        assertThat(s.peakParticipantCount()).isEqualTo(1);
        assertThat(s.status()).isEqualTo((short) 1); // 从未有第 2 人 → 未接通
    }

    @Test
    void groupRoomInferredFromRoomId() {
        String room = "675693157177884672"; // 非 p2p- → 群
        manager.join(room, "10001", channel(), null, "video");
        manager.leave(room, "10001", CallRoomManager.REASON_NORMAL);

        assertThat(captureArchive().chatType()).isEqualTo((short) 2);
    }

    @Test
    void disconnectRemovesMemberAndRecordsReason() {
        String room = "p2p-10001-10002";
        manager.join(room, "10001", channel(), null, "video");
        Channel bChannel = channel();
        manager.join(room, "10002", bChannel, null, "video");

        // B 断线：移除 B，房间仍有 A → 未关闭
        var outcomes = manager.disconnect(bChannel);
        assertThat(outcomes).hasSize(1);
        assertThat(outcomes.get(0).userId()).isEqualTo("10002");
        assertThat(outcomes.get(0).roomClosed()).isFalse();
        verify(archiver, never()).archive(org.mockito.ArgumentMatchers.any());

        // A 离开 → 关闭并归档，B 明细的离开原因为 disconnect
        manager.leave(room, "10001", CallRoomManager.REASON_NORMAL);
        CallSnapshot s = captureArchive();
        CallSnapshot.Participant b = s.participants().stream()
                .filter(p -> p.userId().equals("10002")).findFirst().orElseThrow();
        assertThat(b.leaveReason()).isEqualTo(CallRoomManager.REASON_DISCONNECT);
    }

    @Test
    void archiveCalledExactlyOncePerCall() {
        String room = "p2p-1-2";
        manager.join(room, "1", channel(), null, "video");
        manager.join(room, "2", channel(), null, "video");
        manager.leave(room, "1", CallRoomManager.REASON_NORMAL);
        manager.leave(room, "2", CallRoomManager.REASON_NORMAL);
        verify(archiver, times(1)).archive(org.mockito.ArgumentMatchers.any());
    }
}
