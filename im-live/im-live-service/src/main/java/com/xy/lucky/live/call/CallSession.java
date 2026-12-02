package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMCallResult;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;

/**
 * 一通 1:1 电话的权威会话状态。
 *
 * <p>两层状态：会话级 {@link State} 描述整通电话，参与者级 {@link ParticipantState}
 * 每人一份；会话级由参与者级派生（任一 REJECTED → ENDED(rejected)，双方 CONNECTED → ACTIVE）。
 * 实例<b>不自带并发保护</b>——所有读写必须发生在 {@link CallSessionManager} 的
 * {@code sessions.compute(roomId)} 临界区内（按 key 串行），这是唯一的裁决入口。</p>
 */
@Getter
@Setter
public class CallSession {

    /** 会话级状态。wire 值与 {@link com.xy.lucky.core.model.IMCallState} 的 STATE_* 一致（enum name）。 */
    public enum State {
        INVITING, RINGING, ESTABLISHING, ACTIVE, ENDED;

        public boolean terminal() {
            return this == ENDED;
        }
    }

    /** 参与者级子状态。wire 值与 {@code IMCallState.Participant} 常量一致（enum name）。 */
    public enum ParticipantState {
        INVITED, RINGING, ACCEPTED, CONNECTING, CONNECTED, LEFT, REJECTED, TIMEOUT
    }

    private final String roomId;
    /** 本通电话唯一实例 id：同 roomId 连续两通的 seq 各自起算，客户端按 callId 重置乱序游标。 */
    private final String callId = java.util.UUID.randomUUID().toString();
    private final String callerId;
    private final String calleeId;
    /** video / voice（与 CDR、通话记录气泡同口径）；通话中「切到语音」会降级为 voice。 */
    private String mediaType;
    private final LocalDateTime createdAt;

    private State state = State.INVITING;

    /** userId → 子状态；主叫在前（LinkedHashMap 保序，广播帧里的 participants 顺序稳定）。 */
    private final Map<String, ParticipantState> participants = new LinkedHashMap<>();

    /** 下行帧版本号；每次广播自增，客户端据此丢弃过期帧。 */
    private long seq;

    /** 双方媒体首次会合时间（→ ACTIVE）；未接通为 null，durationSec 由它起算。 */
    private LocalDateTime answerTime;

    private LocalDateTime endTime;

    /** ENDED 的权威口径——状态机转移时直接给定，不再从离开原因反推。 */
    private IMCallResult endResult;

    /** 服务端振铃超时（35s）/接通超时（15s）任务，转移时撤销。 */
    private ScheduledFuture<?> ringTimeout;
    private ScheduledFuture<?> connectTimeout;
    /** ACTIVE 最长时长兜底（默认 6h，对齐参与者登记 TTL）：进入 ACTIVE 排期，终态撤销。 */
    private ScheduledFuture<?> activeTimeout;

    public CallSession(String roomId, String callerId, String calleeId, String mediaType, LocalDateTime createdAt) {
        this.roomId = roomId;
        this.callerId = callerId;
        this.calleeId = calleeId;
        this.mediaType = mediaType;
        this.createdAt = createdAt;
        // 主叫发起即视为已接受本通电话；被叫从「被邀请」起步
        participants.put(callerId, ParticipantState.ACCEPTED);
        participants.put(calleeId, ParticipantState.INVITED);
    }

    public boolean isParticipant(String userId) {
        return participants.containsKey(userId);
    }

    public boolean isCaller(String userId) {
        return callerId.equals(userId);
    }

    public boolean isCallee(String userId) {
        return calleeId.equals(userId);
    }

    public ParticipantState participantState(String userId) {
        return participants.get(userId);
    }

    public void setParticipantState(String userId, ParticipantState value) {
        if (participants.containsKey(userId)) {
            participants.put(userId, value);
        }
    }

    /** 双方媒体是否都已会合。 */
    public boolean allConnected() {
        return participants.values().stream().allMatch(s -> s == ParticipantState.CONNECTED);
    }

    /** 是否接通过（到达过 ACTIVE）——CDR 的 status/peak/duration 都以此为准。 */
    public boolean everActive() {
        return answerTime != null;
    }

    public long nextSeq() {
        return ++seq;
    }

    public Map<String, ParticipantState> participantsView() {
        return Collections.unmodifiableMap(participants);
    }

    /** 撤销三类服务端超时（幂等；终态与任何前进转移都要调）。 */
    public void cancelTimeouts() {
        if (ringTimeout != null) {
            ringTimeout.cancel(false);
            ringTimeout = null;
        }
        cancelConnectTimeout();
        if (activeTimeout != null) {
            activeTimeout.cancel(false);
            activeTimeout = null;
        }
    }

    public void cancelConnectTimeout() {
        if (connectTimeout != null) {
            connectTimeout.cancel(false);
            connectTimeout = null;
        }
    }
}
