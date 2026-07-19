package com.xy.lucky.live.room;

import com.xy.lucky.live.media.MediaSessionService;
import com.xy.lucky.live.persistence.CallMessageNotifier;
import com.xy.lucky.live.persistence.CallRecordArchiver;
import com.xy.lucky.live.persistence.CallSnapshot;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 房间生命周期与通话记录（CDR）组装。归档器被 mock，断言房间清空时被调用一次且快照字段正确。
 *
 * <p>channel 用 Netty {@link EmbeddedChannel}（真实 attr 支持）——manager 在 channel attr 上绑定
 * 所在房间做 O(1) 断开清理，mock Channel 的 attr() 会返回 null。</p>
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
        return new EmbeddedChannel();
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
        assertThat(manager.getRoom(room)).as("关闭后房间应从表中移除").isNull();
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
        CallRoomManager.LeaveOutcome outcome = manager.disconnect(bChannel, "10002");
        assertThat(outcome).isNotNull();
        assertThat(outcome.userId()).isEqualTo("10002");
        assertThat(outcome.roomClosed()).isFalse();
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

    /** 同账号重连：新 channel 接管成员；旧 channel 迟到的断开必须 no-op，不得误踢已重连成员。 */
    @Test
    void rejoinReplacesChannel_andStaleDisconnectIsIgnored() {
        String room = "p2p-10001-10002";
        Channel oldChannel = channel();
        Channel newChannel = channel();

        manager.join(room, "10001", oldChannel, null, "video");
        manager.join(room, "10001", newChannel, null, null); // 重连接管

        assertThat(manager.getRoom(room).getUserById("10001").getChannel()).isSameAs(newChannel);

        // 旧连接此后才触发断开清理：成员已被接管，no-op、不关房
        assertThat(manager.disconnect(oldChannel, "10001")).isNull();
        assertThat(manager.getRoom(room)).isNotNull();
        assertThat(manager.getRoom(room).getUserById("10001")).isNotNull();
        verify(archiver, never()).archive(org.mockito.ArgumentMatchers.any());

        // 新连接断开才真正离场并关房
        CallRoomManager.LeaveOutcome outcome = manager.disconnect(newChannel, "10001");
        assertThat(outcome).isNotNull();
        assertThat(outcome.roomClosed()).isTrue();
        assertThat(manager.getRoom(room)).isNull();
    }

    /** 同一连接改 JOIN 其它房间：自动退出旧房（一条连接至多一个房间），结果随 JoinOutcome 带回供广播。 */
    @Test
    void switchingRoomOnSameChannel_leavesPreviousRoom() {
        Channel ch = channel();
        manager.join("p2p-10001-10002", "10001", ch, null, "video");

        CallRoomManager.JoinOutcome outcome = manager.join("p2p-10001-10003", "10001", ch, null, "video");

        assertThat(outcome.previousRoomLeave()).as("改房必须带回旧房离开结果").isNotNull();
        assertThat(outcome.previousRoomLeave().roomClosed()).as("旧房只剩一人，应关闭").isTrue();
        assertThat(manager.getRoom("p2p-10001-10002")).isNull();
        assertThat(manager.getRoom("p2p-10001-10003").getUserById("10001")).isNotNull();
    }

    /** 关房后再加入：全新房间（新 initiator/新 CDR），不受已归档状态污染。 */
    @Test
    void joinAfterClose_startsFreshRoom() {
        String room = "p2p-10001-10002";
        manager.join(room, "10001", channel(), null, "video");
        manager.leave(room, "10001", CallRoomManager.REASON_NORMAL);

        manager.join(room, "10002", channel(), null, "voice");
        assertThat(manager.getRoom(room).getInitiatorId()).isEqualTo("10002");
        assertThat(manager.getRoom(room).getMediaType()).isEqualTo("voice");
    }

    /** 非成员离开 / 未知房间：no-op、返回 null（幂等，不影响在场成员）。 */
    @Test
    void leaveNonMemberOrUnknownRoom_isNoop() {
        assertThat(manager.leave("no-such-room", "10001", "hangup")).isNull();
        manager.join("p2p-10001-10002", "10001", channel(), null, null);
        assertThat(manager.leave("p2p-10001-10002", "99999", "hangup")).isNull();
        assertThat(manager.getRoom("p2p-10001-10002")).isNotNull();
    }

    /** 离开后重进（房间未散）：CDR 会话段重开，最终离开原因以最后一次为准（否则被首段幂等吞掉）。 */
    @Test
    void rejoinAfterLeave_reopensCdrSegment() {
        String room = "p2p-10001-10002";
        manager.join(room, "10001", channel(), null, "video");
        manager.join(room, "10002", channel(), null, null);
        manager.leave(room, "10001", "cancel");

        manager.join(room, "10001", channel(), null, null); // 重进
        manager.leave(room, "10001", "hangup");
        manager.leave(room, "10002", "hangup");

        CallSnapshot s = captureArchive();
        CallSnapshot.Participant p = s.participants().stream()
                .filter(x -> "10001".equals(x.userId())).findFirst().orElseThrow();
        assertThat(p.leaveReason()).as("重进后最终离开原因应覆盖首段的 cancel").isEqualTo("hangup");
        assertThat(p.leaveTime()).isNotNull();
    }
}
