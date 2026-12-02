package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMCallResult;
import com.xy.lucky.core.model.IMCallState;
import com.xy.lucky.live.persistence.CallMessageNotifier;
import com.xy.lucky.live.persistence.CallRecordArchiver;
import com.xy.lucky.live.persistence.CallSnapshot;
import com.xy.lucky.rpc.api.live.CallControlAck;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/**
 * CallSession 权威状态机：转移守卫、竞态先到者赢、ENDED 直接给定 result 落 CDR/气泡。
 * 广播器/归档均为 mock，断言以「下发的 call.state 帧序列 + 归档口径」为准。
 */
@ExtendWith(MockitoExtension.class)
class CallSessionManagerTest {

    private static final String CALLER = "10001";
    private static final String CALLEE = "10002";
    private static final String ROOM = "call-p2p-video-10001-10002";

    @Mock
    private CallStateBroadcaster broadcaster;

    @Mock
    private CallRecordArchiver archiver;

    @Mock
    private CallMessageNotifier notifier;

    @Mock
    private CallParticipantRegistry participantRegistry;

    @InjectMocks
    private CallSessionManager manager;

    @BeforeEach
    void setUp() {
        // Mockito 场景下 @Value 不生效，默认 0 会让超时立即触发——显式给出测试值
        ReflectionTestUtils.setField(manager, "ringTimeoutMs", 5_000L);
        ReflectionTestUtils.setField(manager, "connectTimeoutMs", 5_000L);
        ReflectionTestUtils.setField(manager, "endedRetentionMs", 60_000L);
        ReflectionTestUtils.setField(manager, "maxActiveDurationMs", 60_000L);
    }

    private List<IMCallState> framesTo(String userId) {
        ArgumentCaptor<IMCallState> captor = ArgumentCaptor.forClass(IMCallState.class);
        verify(broadcaster, atLeastOnce()).send(eq(userId), captor.capture());
        return captor.getAllValues();
    }

    // ---------------- 正常链路 ----------------

    @Test
    void happyPath_startRingingAcceptJoinHangup() {
        assertThat(manager.start(ROOM, CALLER, CALLEE, "video", "r1").isAccepted()).isTrue();
        assertThat(manager.ringing(ROOM, CALLEE, "r2").isAccepted()).isTrue();
        assertThat(manager.accept(ROOM, CALLEE, "r3").isAccepted()).isTrue();
        manager.onMediaJoined(ROOM, CALLER);
        manager.onMediaJoined(ROOM, CALLEE);
        assertThat(manager.hangup(ROOM, CALLER, false, "r4").isAccepted()).isTrue();

        List<IMCallState> frames = framesTo(CALLER);
        assertThat(frames).extracting(IMCallState::getSessionState)
                .containsSubsequence("INVITING", "RINGING", "ESTABLISHING", "ACTIVE", "ENDED");
        // seq 在同一 callId 内严格单调
        assertThat(frames).extracting(IMCallState::getCallId).containsOnly(frames.getFirst().getCallId());
        assertThat(frames).extracting(IMCallState::getSeq).isSorted().doesNotHaveDuplicates();
        // ENDED 帧带权威口径：接通后挂断 = COMPLETED
        assertThat(frames.getLast().getEndReason()).isEqualTo(IMCallResult.COMPLETED.getCode());

        // CDR + 气泡由状态机直接给定 result，不再反推
        ArgumentCaptor<CallSnapshot> snapshot = ArgumentCaptor.forClass(CallSnapshot.class);
        verify(archiver).archive(snapshot.capture());
        assertThat(snapshot.getValue().status()).isZero();
        assertThat(snapshot.getValue().peakParticipantCount()).isEqualTo(2);
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.COMPLETED));
    }

    @Test
    void calleeHangupDuringActive_endsRoomForBothParticipants() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.accept(ROOM, CALLEE, "r2");
        manager.onMediaJoined(ROOM, CALLER);
        manager.onMediaJoined(ROOM, CALLEE);

        assertThat(manager.hangup(ROOM, CALLEE, false, "r3").isAccepted()).isTrue();
        assertThat(framesTo(CALLER).getLast().getSessionState()).isEqualTo("ENDED");
        assertThat(framesTo(CALLEE).getLast().getSessionState()).isEqualTo("ENDED");
        assertThat(framesTo(CALLER).getLast().getEndReason()).isEqualTo(IMCallResult.COMPLETED.getCode());
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.COMPLETED));
    }

    @Test
    void calleeHangupWhileEstablishing_endsRoomInsteadOfBeingRejectedAsCancel() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.accept(ROOM, CALLEE, "r2");

        assertThat(manager.hangup(ROOM, CALLEE, false, "r3").isAccepted()).isTrue();
        assertThat(framesTo(CALLER).getLast().getSessionState()).isEqualTo("ENDED");
        assertThat(framesTo(CALLEE).getLast().getSessionState()).isEqualTo("ENDED");
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.CANCELED));
    }

    // ---------------- 竞态：先到者赢 ----------------

    @Test
    void cancelBeatsAccept_lateAcceptRejectedWithEnded() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        assertThat(manager.cancel(ROOM, CALLER, "r2").isAccepted()).isTrue();

        CallControlAck lateAccept = manager.accept(ROOM, CALLEE, "r3");
        assertThat(lateAccept.isAccepted()).isFalse();
        assertThat(lateAccept.getCode()).isEqualTo(CallControlAck.CODE_ENDED);
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.CANCELED));
    }

    @Test
    void acceptBeatsCancel_cancelLandsOnEstablishingAsAbandon() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        assertThat(manager.accept(ROOM, CALLEE, "r2").isAccepted()).isTrue();

        // 后到的 cancel 不被拒：落在 ESTABLISHING 上按「未接通放弃」收敛，双方拿到同一份 ENDED
        assertThat(manager.cancel(ROOM, CALLER, "r3").isAccepted()).isTrue();
        assertThat(framesTo(CALLEE).getLast().getSessionState()).isEqualTo("ENDED");
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.CANCELED));
    }

    // ---------------- 守卫 ----------------

    @Test
    void roleGuards_actorMustMatchRole() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        assertThat(manager.accept(ROOM, CALLER, "r2").getCode()).isEqualTo(CallControlAck.CODE_FORBIDDEN);
        assertThat(manager.cancel(ROOM, CALLEE, "r3").getCode()).isEqualTo(CallControlAck.CODE_FORBIDDEN);
        assertThat(manager.reject(ROOM, "30003", "r4").getCode()).isEqualTo(CallControlAck.CODE_FORBIDDEN);
    }

    @Test
    void startBusyWhileLive() {
        // 房间号已是不透明 uuid、不再校验「房间号 vs 参与者」；进行中的同房再发起 → BUSY
        assertThat(manager.start(ROOM, CALLER, CALLEE, "video", "r2").isAccepted()).isTrue();
        assertThat(manager.start(ROOM, CALLER, CALLEE, "video", "r3").getCode())
                .isEqualTo(CallControlAck.CODE_BUSY);
    }

    /** 房间号口径与 CallRoomAuthorizer 一致：非 call-p2p- 前缀（群房间号/任意串）不得建 1:1 会话；缺省仍由服务端生成。 */
    @Test
    void startRejectsNonP2pRoomId_blankStillGenerated() {
        assertThat(manager.start("675693157177884672", CALLER, CALLEE, "video", "r1").getCode())
                .isEqualTo(CallControlAck.CODE_FORBIDDEN);
        assertThat(manager.start("call-group-1-abc", CALLER, CALLEE, "video", "r2").getCode())
                .isEqualTo(CallControlAck.CODE_FORBIDDEN);
        verify(broadcaster, org.mockito.Mockito.never()).send(any(), any());
        verify(participantRegistry, org.mockito.Mockito.never()).register(any(), any(), any());

        assertThat(manager.start(null, CALLER, CALLEE, "voice", "r3").isAccepted()).isTrue();
        assertThat(framesTo(CALLER).getLast().getRoomId()).startsWith("call-p2p-voice-");
    }

    @Test
    void rejectEndsCall_thenRoomCanStartAgain() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        assertThat(manager.reject(ROOM, CALLEE, "r2").isAccepted()).isTrue();
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.REJECTED));
        // ENDED 墓碑不挡新通话：同房间可立即重呼，callId 更新、seq 重新起算
        assertThat(manager.start(ROOM, CALLER, CALLEE, "video", "r3").isAccepted()).isTrue();
        List<IMCallState> frames = framesTo(CALLER);
        assertThat(frames.getLast().getCallId()).isNotEqualTo(frames.getFirst().getCallId());
        assertThat(frames.getLast().getSessionState()).isEqualTo("INVITING");
    }

    // ---------------- 忙线（参与者级索引） ----------------

    @Test
    void calleeBusy_secondCallInstantlyEndedBusy() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1"); // A→B 振铃中
        CallControlAck ack = manager.start("call-p2p-video-10002-30003", "30003", CALLEE, "video", "r2"); // C→B
        assertThat(ack.getCode()).isEqualTo(CallControlAck.CODE_BUSY);
        // 主叫 C 收到权威 ENDED(busy)：气泡「对方忙线中/忙线未接听」（对齐微信）
        IMCallState last = framesTo("30003").getLast();
        assertThat(last.getSessionState()).isEqualTo("ENDED");
        assertThat(last.getEndReason()).isEqualTo(IMCallResult.BUSY.getCode());
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.BUSY));
    }

    // ---------------- 状态自救 / 切到语音 ----------------

    @Test
    void syncState_resendsLatestFrameToRequesterOnly_withoutSeqBump() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        List<IMCallState> before = framesTo(CALLER);
        long seqBefore = before.getLast().getSeq();

        assertThat(manager.syncState(ROOM, CALLER, "r2").isAccepted()).isTrue();
        List<IMCallState> after = framesTo(CALLER);
        assertThat(after).hasSize(before.size() + 1);
        assertThat(after.getLast().getSeq()).isEqualTo(seqBefore); // 重发非转移
        // 非参与者/不存在的会话拿不到快照
        assertThat(manager.syncState(ROOM, "30003", "r3").getCode()).isEqualTo(CallControlAck.CODE_FORBIDDEN);
        assertThat(manager.syncState("call-p2p-video-1-2", CALLER, "r4").getCode()).isEqualTo(CallControlAck.CODE_NOT_FOUND);
    }

    @Test
    void switchToVoice_downgradesMediaTypeAndBroadcasts() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        // 未接通不可切换
        assertThat(manager.switchToVoice(ROOM, CALLER, "r2").getCode())
                .isEqualTo(CallControlAck.CODE_ILLEGAL_STATE);
        manager.accept(ROOM, CALLEE, "r3");
        assertThat(manager.switchToVoice(ROOM, CALLER, "r4").isAccepted()).isTrue();
        IMCallState last = framesTo(CALLEE).getLast();
        assertThat(last.getMediaType()).isEqualTo("voice");
        // 幂等：重复切换受理但不再广播
        int frames = framesTo(CALLEE).size();
        assertThat(manager.switchToVoice(ROOM, CALLEE, "r5").isAccepted()).isTrue();
        assertThat(framesTo(CALLEE)).hasSize(frames);
        // CDR 随降级落语音口径
        manager.hangup(ROOM, CALLER, false, "r6");
        ArgumentCaptor<CallSnapshot> snapshot = ArgumentCaptor.forClass(CallSnapshot.class);
        verify(archiver).archive(snapshot.capture());
        assertThat(snapshot.getValue().mediaType()).isEqualTo("voice");
    }

    @Test
    void callerBusy_startElsewhereRejectedWithoutSession() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1"); // A→B
        CallControlAck ack = manager.start("call-p2p-video-10001-30003", CALLER, "30003", "video", "r2"); // A→C
        assertThat(ack.getCode()).isEqualTo(CallControlAck.CODE_BUSY);
        // 不建会话、不打扰 C
        verify(broadcaster, org.mockito.Mockito.never()).send(eq("30003"), any());
    }

    @Test
    void busyIndexClearedOnFinish_userCallableAgain() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.cancel(ROOM, CALLER, "r2"); // 主叫取消 → ENDED，忙线占位释放
        assertThat(manager.start("call-p2p-video-10002-30003", "30003", CALLEE, "video", "r3").isAccepted()).isTrue();
    }

    @Test
    void concurrentCallsToSameCallee_onlyOneReservationWins() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch fire = new CountDownLatch(1);
        try {
            Future<CallControlAck> first = pool.submit(() -> {
                ready.countDown();
                fire.await();
                return manager.start(ROOM, CALLER, CALLEE, "video", "r1");
            });
            Future<CallControlAck> second = pool.submit(() -> {
                ready.countDown();
                fire.await();
                return manager.start("call-p2p-video-10002-30003", "30003", CALLEE, "video", "r2");
            });

            assertThat(ready.await(1, TimeUnit.SECONDS)).isTrue();
            fire.countDown();
            List<CallControlAck> results = List.of(first.get(2, TimeUnit.SECONDS), second.get(2, TimeUnit.SECONDS));

            assertThat(results).filteredOn(CallControlAck::isAccepted).hasSize(1);
            assertThat(results).filteredOn(ack -> CallControlAck.CODE_BUSY.equals(ack.getCode())).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void startFailure_releasesBusyReservations() {
        manager.shutdown();

        assertThatThrownBy(() -> manager.start(ROOM, CALLER, CALLEE, "video", "r1"))
                .isInstanceOf(java.util.concurrent.RejectedExecutionException.class);

        Map<?, ?> busyIndex = (Map<?, ?>) ReflectionTestUtils.getField(manager, "activeRoomByUser");
        assertThat(busyIndex).isEmpty();
    }

    // ---------------- 服务端超时 ----------------

    @Test
    void ringTimeout_convergesToNoAnswer() throws InterruptedException {
        ReflectionTestUtils.setField(manager, "ringTimeoutMs", 60L);
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        Thread.sleep(400);
        assertThat(manager.accept(ROOM, CALLEE, "r2").getCode()).isEqualTo(CallControlAck.CODE_ENDED);
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.NO_ANSWER));
        assertThat(framesTo(CALLEE).getLast().getEndReason()).isEqualTo(IMCallResult.NO_ANSWER.getCode());
    }

    @Test
    void connectTimeout_afterAcceptWithoutMedia_convergesToFailed() throws InterruptedException {
        ReflectionTestUtils.setField(manager, "connectTimeoutMs", 60L);
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.accept(ROOM, CALLEE, "r2");
        Thread.sleep(400);
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.FAILED));
    }

    /**
     * ACTIVE 兜底：双方 leave/断线事件都丢失时，最长时长到期强制 ENDED(failed)，释放忙线与登记；
     * 正常挂断（终态）必须撤销该定时器，不得在挂断后再补一刀。
     */
    @Test
    void activeTimeout_forcesFailedEnd_andIsCancelledOnNormalEnd() throws InterruptedException {
        ReflectionTestUtils.setField(manager, "maxActiveDurationMs", 60L);
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.accept(ROOM, CALLEE, "r2");
        manager.onMediaJoined(ROOM, CALLER);
        manager.onMediaJoined(ROOM, CALLEE);
        assertThat(framesTo(CALLER).getLast().getSessionState()).isEqualTo("ACTIVE");
        Thread.sleep(400);
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.FAILED));
        assertThat(framesTo(CALLEE).getLast().getEndReason()).isEqualTo(IMCallResult.FAILED.getCode());
        // 忙线占位随终态释放：双方可再被呼叫
        assertThat(manager.start("call-p2p-video-10002-30003", "30003", CALLEE, "video", "r3").isAccepted()).isTrue();

        // 正常挂断早于到期：定时器被撤销，不再触发第二次 finish
        String room2 = "call-p2p-video-2-3";
        manager.start(room2, "2", "3", "video", "r4");
        manager.accept(room2, "3", "r5");
        manager.onMediaJoined(room2, "2");
        manager.onMediaJoined(room2, "3");
        assertThat(manager.hangup(room2, "2", false, "r6").isAccepted()).isTrue();
        Thread.sleep(300);
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.COMPLETED));
        verify(notifier, org.mockito.Mockito.times(1)).notifyCallEnded(any(), eq(IMCallResult.FAILED));
    }

    // ---------------- 墓碑清理 ----------------

    /**
     * 同 roomId 在墓碑保留期内重呼：旧墓碑到期清理只能在「墓碑仍是自己」时删登记，
     * 否则会误删新会话刚 register 的 Redis 登记，跨实例入会鉴权/归档去重随之失效。
     */
    @Test
    void tombstoneCleanup_doesNotUnregisterReplacementSession() throws InterruptedException {
        ReflectionTestUtils.setField(manager, "endedRetentionMs", 100L);
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.reject(ROOM, CALLEE, "r2"); // 墓碑 #1，100ms 后清理
        assertThat(manager.start(ROOM, CALLER, CALLEE, "video", "r3").isAccepted()).isTrue(); // 同房重呼

        Thread.sleep(400);
        // 墓碑 #1 到期：sessions 里已是新会话，不得删登记；新会话仍活着、仍是参与者
        verify(participantRegistry, org.mockito.Mockito.never()).unregister(ROOM);
        assertThat(manager.isParticipant(ROOM, CALLER)).isTrue();
        assertThat(manager.accept(ROOM, CALLEE, "r4").isAccepted()).isTrue();

        // 新会话终态 + 保留期过后才真正清理登记（恰一次）
        manager.hangup(ROOM, CALLER, false, "r5");
        Thread.sleep(400);
        verify(participantRegistry, org.mockito.Mockito.times(1)).unregister(ROOM);
        assertThat(manager.syncState(ROOM, CALLER, "r6").getCode()).isEqualTo(CallControlAck.CODE_NOT_FOUND);
    }

    // ---------------- 媒体面驱动 ----------------

    @Test
    void mediaLeaveDuringActive_endsCompleted() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.accept(ROOM, CALLEE, "r2");
        manager.onMediaJoined(ROOM, CALLER);
        manager.onMediaJoined(ROOM, CALLEE);
        manager.onMediaLeft(ROOM, CALLEE, "disconnect");
        // 接通过即已完成——与既有 CDR 口径一致（peak>=2 ⇒ COMPLETED）
        verify(notifier).notifyCallEnded(any(), eq(IMCallResult.COMPLETED));
    }

    @Test
    void mediaJoinBeforeStart_presenceBackfilled_reachesActive() {
        // 实测事故复现：桌面主叫「先进 /live、后发 701」，join 早于会话创建。
        // 修复前主叫 CONNECTED 丢失 → 永远到不了 ACTIVE → 15s 被误判 FAILED 强杀。
        manager.onMediaJoined(ROOM, CALLER); // 会话尚不存在
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        manager.accept(ROOM, CALLEE, "r2");
        manager.onMediaJoined(ROOM, CALLEE);
        assertThat(framesTo(CALLER).getLast().getSessionState()).isEqualTo("ACTIVE");

        // 接通后挂断 = COMPLETED（此前这种时序会话早死、挂断拿 ended、对端一帧收不到）
        manager.hangup(ROOM, CALLER, false, "r3");
        IMCallState last = framesTo(CALLEE).getLast();
        assertThat(last.getSessionState()).isEqualTo("ENDED");
        assertThat(last.getEndReason()).isEqualTo(IMCallResult.COMPLETED.getCode());
    }

    @Test
    void mediaPresence_clearedOnLeave_noStaleBackfill() {
        // 进过房又退了：presence 必须清掉，下一通不得把不在房的人回填成 CONNECTED
        manager.onMediaJoined(ROOM, CALLER);
        manager.onMediaLeft(ROOM, CALLER, "cancel");
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        IMCallState first = framesTo(CALLER).getLast();
        assertThat(first.getParticipants())
                .filteredOn(p -> p.getUserId().equals(CALLER))
                .allMatch(p -> "ACCEPTED".equals(p.getState()));
    }

    @Test
    void mediaJoinBeforeAccept_promotesToActiveOnAccept() {
        manager.start(ROOM, CALLER, CALLEE, "video", "r1");
        // 桌面端媒体先行：双方都在振铃期进了媒体房间，accept 受理后直接接通
        manager.onMediaJoined(ROOM, CALLER);
        manager.onMediaJoined(ROOM, CALLEE);
        manager.accept(ROOM, CALLEE, "r2");
        assertThat(framesTo(CALLER).getLast().getSessionState()).isEqualTo("ACTIVE");
    }
}
