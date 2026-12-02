package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMCallResult;
import com.xy.lucky.core.model.IMCallState;
import com.xy.lucky.live.call.CallSession.ParticipantState;
import com.xy.lucky.live.call.CallSession.State;
import com.xy.lucky.live.constant.CallEndReason;
import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.persistence.CallMessageNotifier;
import com.xy.lucky.live.persistence.CallRecordArchiver;
import com.xy.lucky.live.persistence.CallSnapshot;
import com.xy.lucky.live.util.Daemons;
import com.xy.lucky.rpc.api.live.CallControlAck;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static com.xy.lucky.live.media.MediaSessionService.PROVIDER;

/**
 * 1:1 呼叫控制的唯一状态机。
 *
 * <p>所有状态转移都在 {@code sessions.compute(roomId)} 临界区内串行裁决（与
 * {@link com.xy.lucky.live.room.CallRoomManager} 同一并发套路）：「主叫取消 vs 被叫接听」
 * 这类竞态<b>先到者赢</b>，输家的意图撞上新状态被守卫拒绝，两端最终收到同一份权威状态。
 * 每次转移后经 {@link CallStateBroadcaster} 把 {@code call.state} 帧下发到双方 IM 主连接。</p>
 *
 * <p>振铃(35s)/接通(15s)/通话最长时长(6h 兜底)超时由<b>服务端</b>统一调度，替代两端客户端各自的定时器；
 * ENDED 时由状态机直接给定 {@link IMCallResult} 落 CDR + 通话记录气泡，不再从
 * 离开原因反推。媒体面（/live 房间 join/leave）经 {@link #onMediaJoined}/{@link #onMediaLeft}
 * 驱动参与者 CONNECTED/LEFT，双方会合即 ACTIVE。</p>
 *
 * <p><b>多实例（Kafka 模式已支持）：</b>控制信令与媒体事件均经 Kafka key=roomId 分区亲和,
 * 同一 roomId 固定落同一实例的状态机(connect 上行发布前补齐 start 帧 roomId;媒体 join/leave 经
 * {@link CallMediaEventBus} 回环同 topic);入会鉴权与归档去重经 {@link CallParticipantRegistry}
 * 跨实例可读。实例扩缩容触发 Kafka rebalance 时,进行中通话的内存态在旧实例——新意图落新实例得
 * not_found,该通话中断(超时/TTL 收敛),新呼叫立即正常,与业界通话类服务的故障语义一致。
 * <b>RabbitMQ 模式无分区亲和,仍仅支持单实例。</b></p>
 */
@Slf4j
@Component
public class CallSessionManager {

    private final Map<String, CallSession> sessions = new ConcurrentHashMap<>();

    /** 当前活跃通话会话数（供 Prometheus 指标导出；含振铃中）。 */
    public int activeSessionCount() {
        return sessions.size();
    }

    /**
     * 参与者级忙线索引：userId → 其活跃会话的 roomId（发起即登记：振铃中也算忙线）。
     * 会话按 roomId 分 key，仅凭 sessions 无法回答「这个人是否已在别的通话里」——
     * B 与 A 通话时 C 呼 B 是另一个 roomId，必须靠此索引拦下。{@link #finish} 里条件清除
     * （remove(user, roomId)），忙线瞬时会话未登记过、清除自然 no-op。
     * 发起时用 {@code putIfAbsent} 原子预占双方；第二个并发呼叫必然失败，不存在双振铃窗口。
     * 预占第二人失败会回滚第一人的占位，终态按 roomId 条件释放，避免误删后续通话。
     */
    private final Map<String, String> activeRoomByUser = new ConcurrentHashMap<>();

    /**
     * 媒体在房 presence：roomId → 当前在 /live 房间内的用户。<b>无论会话是否存在都跟踪</b>——
     * 桌面主叫是「先进媒体房、后发 701」，join 事件先于会话创建到达，若不在 {@link #start}
     * 时回填，主叫的 CONNECTED 会永久丢失 → 会话永远到不了 ACTIVE → 接通 15s 被误判 FAILED
     * 强杀（实测：双方都在房、everActive=false）。leave/断线时清除，房间空则移除整个 key。
     */
    private final Map<String, Set<String>> mediaPresence = new ConcurrentHashMap<>();

    /** 超时调度线程（任务本体重新进入 compute 临界区，线程本身无共享状态）。 */
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(Daemons.factory("im-live-call-timeout"));

    private final CallStateBroadcaster broadcaster;
    private final CallRecordArchiver callRecordArchiver;
    private final CallMessageNotifier callMessageNotifier;
    private final CallParticipantRegistry participantRegistry;

    public CallSessionManager(CallStateBroadcaster broadcaster,
                              CallRecordArchiver callRecordArchiver,
                              CallMessageNotifier callMessageNotifier,
                              CallParticipantRegistry participantRegistry) {
        this.broadcaster = broadcaster;
        this.callRecordArchiver = callRecordArchiver;
        this.callMessageNotifier = callMessageNotifier;
        this.participantRegistry = participantRegistry;
    }

    @Value("${lucky.im.live.call.ring-timeout-ms:35000}")
    private long ringTimeoutMs;

    @Value("${lucky.im.live.call.connect-timeout-ms:15000}")
    private long connectTimeoutMs;

    /** ENDED 墓碑保留时长：迟到的意图能拿到 {@code ended} 而非 {@code not_found}，之后清理。 */
    @Value("${lucky.im.live.call.ended-retention-ms:60000}")
    private long endedRetentionMs;

    /**
     * ACTIVE 最长时长兜底（默认 6h，对齐 {@link CallParticipantRegistry} 的登记 TTL）：
     * 双方 leave/断线事件都丢失时会话不会永远挂在 ACTIVE 占着忙线与登记，到期按 FAILED 收敛。
     */
    @Value("${lucky.im.live.call.max-active-duration-ms:21600000}")
    private long maxActiveDurationMs;

    // ---------------- 控制意图（connect 直投，经 CallSignalRouter 裁决） ----------------

    /** 发起：建会话（INVITING）、双方下发首帧、起服务端振铃超时。 */
    public CallControlAck start(String roomId, String callerId, String calleeId, String mediaType, String requestId) {
        if (isBlank(callerId) || isBlank(calleeId) || callerId.equals(calleeId)) {
            return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "参与者不合法");
        }
        // 房间号由主叫携带（自描述 call-p2p-<media>-<uuid>，不编码 userId；入会鉴权改查本会话参与者，见 isParticipant）；
        // 缺省则服务端生成一个，主叫从 INVITING 帧回读后入房。
        // 非 p2p 前缀一律拒：与 CallRoomAuthorizer 口径一致（非 p2p 房间按群房间走群成员鉴权），
        // 否则 1:1 会话可被挂到群房间号/任意串上，入会鉴权与归档口径两侧错位。
        if (!isBlank(roomId) && !roomId.startsWith(Constants.P2P_ROOM_PREFIX)) {
            return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "房间号不合法");
        }
        final String room = isBlank(roomId) ? newRoomId(mediaType) : roomId;
        AtomicReference<CallControlAck> ack = new AtomicReference<>();
        sessions.compute(room, (id, existing) -> {
            if (existing != null && !existing.getState().terminal()) {
                ack.set(CallControlAck.rejected(CallControlAck.CODE_BUSY, "已有进行中的通话"));
                return existing;
            }
            Reservation reservation = reserveParticipants(room, callerId, calleeId);
            // 主叫自身已在别的通话里：直接拒受理，不建会话（客户端 UI 一般已拦，这里兜底）
            if (reservation == Reservation.CALLER_BUSY) {
                ack.set(CallControlAck.rejected(CallControlAck.CODE_BUSY, "您已在通话中"));
                return existing;
            }
            // 被叫忙线（含振铃中）：建瞬时会话立刻 ENDED(rejected)——与被叫端本地忙线自动回拒
            // 同一口径：主叫收到权威 ENDED 帧即刻收尾，双方会话里落一条「已拒绝」记录。
            // 被叫端收到的这帧属外部通话（roomId 非其当前通话），由客户端归属守卫忽略。
            if (reservation == Reservation.CALLEE_BUSY) {
                CallSession busy = new CallSession(room, callerId, calleeId,
                        normalizeMediaType(mediaType), LocalDateTime.now());
                busy.setParticipantState(calleeId, ParticipantState.REJECTED);
                finish(busy, IMCallResult.BUSY);
                ack.set(CallControlAck.rejected(CallControlAck.CODE_BUSY, "对方正在通话中"));
                log.info("被叫忙线，通话即拒: event=live.call action=start status=rejected reason=callee_busy roomId={} callerId={} calleeId={} requestId={}",
                        room, callerId, calleeId, requestId);
                return busy; // ENDED 墓碑，占位防重复即拒风暴，定时清理
            }
            CallSession session = new CallSession(room, callerId, calleeId,
                    normalizeMediaType(mediaType), LocalDateTime.now());
            try {
                // 回填媒体在房状态：桌面主叫先进 /live 再发起，join 事件早于会话创建，
                // 不回填则该参与者的 CONNECTED 永久丢失、会话到不了 ACTIVE（见 mediaPresence 注释）
                Set<String> present = mediaPresence.getOrDefault(room, Set.of());
                for (String userId : session.participantsView().keySet()) {
                    if (present.contains(userId)) {
                        session.setParticipantState(userId, ParticipantState.CONNECTED);
                    }
                }
                session.setRingTimeout(scheduler.schedule(
                        () -> onRingTimeout(room, session), ringTimeoutMs, TimeUnit.MILLISECONDS));
                // 多实例:参与者集合落 Redis(入会鉴权/归档去重的跨实例读面);状态机本体仍在本实例
                participantRegistry.register(room, callerId, calleeId);
                broadcastState(session);
                // 双方都已在房（重拨/眩光等边界）：发起即接通，不再等 accept
                promoteIfAllConnected(session);
                ack.set(CallControlAck.ok());
                log.info("通话发起: event=live.call action=start status=success roomId={} callerId={} calleeId={} mediaType={} requestId={} presentCount={}",
                        room, callerId, calleeId, session.getMediaType(), requestId, present.size());
                return session;
            } catch (RuntimeException failure) {
                session.cancelTimeouts();
                releaseParticipants(session);
                throw failure;
            }
        });
        return ack.get();
    }

    private enum Reservation {
        RESERVED, CALLER_BUSY, CALLEE_BUSY
    }

    /** 原子预占双方，避免不同 roomId 的并发 start 同时把同一被叫拉入两通电话。 */
    private Reservation reserveParticipants(String roomId, String callerId, String calleeId) {
        if (!reserve(callerId, roomId)) {
            return Reservation.CALLER_BUSY;
        }
        if (reserve(calleeId, roomId)) {
            return Reservation.RESERVED;
        }
        activeRoomByUser.remove(callerId, roomId);
        return Reservation.CALLEE_BUSY;
    }

    private boolean reserve(String userId, String roomId) {
        String occupied = activeRoomByUser.putIfAbsent(userId, roomId);
        return occupied == null || occupied.equals(roomId);
    }

    /** 被叫端来电 UI 已弹出：INVITING → RINGING（幂等；已过此阶段则静默受理）。 */
    public CallControlAck ringing(String roomId, String actorId, String requestId) {
        return transition(roomId, actorId, requestId, "ringing", session -> {
            if (!session.isCallee(actorId)) {
                return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "仅被叫可上报振铃");
            }
            if (session.getState() != State.INVITING) {
                return CallControlAck.ok(); // 已 RINGING/更后：幂等受理，不回退不重播
            }
            session.setState(State.RINGING);
            if (session.participantState(actorId) == ParticipantState.INVITED) {
                session.setParticipantState(actorId, ParticipantState.RINGING);
            }
            broadcastState(session);
            return CallControlAck.ok();
        });
    }

    /** 被叫接受：RINGING（或回执丢失时的 INVITING）→ ESTABLISHING，起接通超时。 */
    public CallControlAck accept(String roomId, String actorId, String requestId) {
        return transition(roomId, actorId, requestId, "accept", session -> {
            if (!session.isCallee(actorId)) {
                return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "仅被叫可接听");
            }
            State state = session.getState();
            if (state == State.ESTABLISHING || state == State.ACTIVE) {
                return CallControlAck.ok(); // 重复 accept：幂等受理
            }
            if (state != State.INVITING && state != State.RINGING) {
                return CallControlAck.rejected(CallControlAck.CODE_ILLEGAL_STATE, "当前状态不可接听");
            }
            session.cancelTimeouts();
            session.setState(State.ESTABLISHING);
            // 已经在媒体房间里的一方（主叫通常发起即进房）保持 CONNECTED，不回退
            for (String userId : session.participantsView().keySet()) {
                if (session.participantState(userId) != ParticipantState.CONNECTED) {
                    session.setParticipantState(userId, ParticipantState.CONNECTING);
                }
            }
            session.setConnectTimeout(scheduler.schedule(
                    () -> onConnectTimeout(roomId, session), connectTimeoutMs, TimeUnit.MILLISECONDS));
            broadcastState(session);
            // 双方在振铃期就都已进房（媒体先行）：接听即接通
            promoteIfAllConnected(session);
            return CallControlAck.ok();
        });
    }

    /** 被叫拒绝：接通前 → ENDED(rejected)。 */
    public CallControlAck reject(String roomId, String actorId, String requestId) {
        return transition(roomId, actorId, requestId, "reject", session -> {
            if (!session.isCallee(actorId)) {
                return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "仅被叫可拒绝");
            }
            if (session.getState() != State.INVITING && session.getState() != State.RINGING) {
                return CallControlAck.rejected(CallControlAck.CODE_ILLEGAL_STATE, "已过可拒绝阶段");
            }
            session.setParticipantState(actorId, ParticipantState.REJECTED);
            finish(session, IMCallResult.REJECTED);
            return CallControlAck.ok();
        });
    }

    /** 主叫取消：接通前 → ENDED(canceled)；已 ACTIVE 则按挂断收敛（竞态先到者赢）。 */
    public CallControlAck cancel(String roomId, String actorId, String requestId) {
        return transition(roomId, actorId, requestId, "cancel", session -> {
            if (!session.isCaller(actorId)) {
                return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "仅主叫可取消");
            }
            session.setParticipantState(actorId, ParticipantState.LEFT);
            // ESTABLISHING 上的 cancel＝对端已接、媒体未齐时主叫放弃——仍未接通，按已取消收口
            finish(session, session.getState() == State.ACTIVE ? IMCallResult.COMPLETED : IMCallResult.CANCELED);
            return CallControlAck.ok();
        });
    }

    /** 挂断/失败：ACTIVE → completed；未接通按角色收敛（主叫=取消 / 被叫=拒绝）；failed 一律记异常。 */
    public CallControlAck hangup(String roomId, String actorId, boolean failed, String requestId) {
        return transition(roomId, actorId, requestId, failed ? "failed" : "hangup", session -> {
            session.setParticipantState(actorId, ParticipantState.LEFT);
            IMCallResult result;
            if (failed) {
                result = IMCallResult.FAILED;
            } else if (session.getState() == State.ACTIVE) {
                result = IMCallResult.COMPLETED;
            } else if (session.getState() == State.ESTABLISHING) {
                result = IMCallResult.CANCELED;
            } else {
                result = session.isCaller(actorId) ? IMCallResult.CANCELED : IMCallResult.REJECTED;
            }
            finish(session, result);
            return CallControlAck.ok();
        });
    }

    /**
     * 查询权威状态：向 actor 本人重发当前会话的最新帧（含 ENDED 墓碑）。
     * seq 不递增——这是「重发」不是「转移」；客户端若并未丢帧，重复帧被其游标丢弃。
     */
    public CallControlAck syncState(String roomId, String actorId, String requestId) {
        if (isBlank(roomId) || isBlank(actorId)) {
            return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "参数不完整");
        }
        AtomicReference<CallControlAck> ack = new AtomicReference<>(
                CallControlAck.rejected(CallControlAck.CODE_NOT_FOUND, "会话不存在"));
        sessions.computeIfPresent(roomId, (id, session) -> {
            if (session.isParticipant(actorId)) {
                sendStateTo(session, actorId);
                ack.set(CallControlAck.ok());
            } else {
                ack.set(CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "非会话参与者"));
            }
            return session;
        });
        return ack.get();
    }

    /** 通话中切到语音（对齐微信）：接通链路上任一方可发起；已是语音则幂等受理。 */
    public CallControlAck switchToVoice(String roomId, String actorId, String requestId) {
        return transition(roomId, actorId, requestId, "switchToVoice", session -> {
            State state = session.getState();
            if (state != State.ESTABLISHING && state != State.ACTIVE) {
                return CallControlAck.rejected(CallControlAck.CODE_ILLEGAL_STATE, "未接通不可切换");
            }
            if (!"voice".equals(session.getMediaType())) {
                session.setMediaType("voice");
                broadcastState(session); // 双方按帧关摄像头、切语音 UI；CDR/气泡随 mediaType 落语音口径
                log.info("通话切到语音: event=live.call action=switch-media status=success roomId={} actorId={} mediaType=voice",
                        roomId, actorId);
            }
            return CallControlAck.ok();
        });
    }

    // ---------------- 媒体面事件（CallRoomManager 的 /live join/leave 驱动） ----------------

    /** 该房间是否由权威会话接管（含 ENDED 墓碑期）——是则媒体房间清空时不再各自归档 CDR。 */
    public boolean ownsRoom(String roomId) {
        if (roomId == null) {
            return false;
        }
        // 本机内存是快路径;多实例下会话在分区 owner 实例,本机查不到时以 Redis 登记为准
        return sessions.containsKey(roomId) || participantRegistry.exists(roomId);
    }

    /**
     * 该用户是否为该房间通话的参与者——供 /live 入会鉴权（{@link com.xy.lucky.live.room.CallRoomAuthorizer}）。
     * 房间号已是不透明 uuid、不再自证参与者，故改由权威会话裁决：主叫收到 INVITING 帧后才入房、被叫接听后入房，
     * 两者入房时会话都已存在。会话不存在（含已清理）即拒，杜绝第三方拿到房间号就入会窃听。
     */
    public boolean isParticipant(String roomId, String userId) {
        if (isBlank(roomId) || isBlank(userId)) {
            return false;
        }
        CallSession session = sessions.get(roomId);
        if (session != null) {
            return session.isParticipant(userId);
        }
        // 多实例:用户 WS 所连实例 ≠ 会话分区 owner 时本机无会话,以 Redis 登记裁决
        return participantRegistry.isParticipant(roomId, userId);
    }

    /** /live 进房：参与者 → CONNECTED；双方会合 → ACTIVE（记 answerTime、撤接通超时）。 */
    public void onMediaJoined(String roomId, String userId) {
        if (roomId == null || userId == null) {
            return;
        }
        // presence 无条件登记（会话可能尚未创建——桌面主叫先进房后发起，start 时据此回填）
        mediaPresence.computeIfAbsent(roomId, id -> ConcurrentHashMap.newKeySet()).add(userId);
        sessions.computeIfPresent(roomId, (id, session) -> {
            if (session.getState().terminal() || !session.isParticipant(userId)) {
                return session;
            }
            session.setParticipantState(userId, ParticipantState.CONNECTED);
            if (!promoteIfAllConnected(session) && session.getState() == State.ESTABLISHING) {
                broadcastState(session); // 接入进度可观测（一方已就位）
            }
            return session;
        });
    }

    /** /live 离房/断线：ACTIVE → completed；ESTABLISHING → 按原因收敛；振铃期忽略（由意图/超时裁决）。 */
    public void onMediaLeft(String roomId, String userId, String reason) {
        if (roomId == null || userId == null) {
            return;
        }
        mediaPresence.computeIfPresent(roomId, (id, users) -> {
            users.remove(userId);
            return users.isEmpty() ? null : users; // 房间空则移除整个 key，presence 不泄漏
        });
        sessions.computeIfPresent(roomId, (id, session) -> {
            if (session.getState().terminal() || !session.isParticipant(userId)) {
                return session;
            }
            State state = session.getState();
            if (state == State.ACTIVE) {
                session.setParticipantState(userId, ParticipantState.LEFT);
                // 接通过即已完成——与既有 CDR 口径一致（peak>=2 ⇒ COMPLETED），断线亦然
                finish(session, IMCallResult.COMPLETED);
            } else if (state == State.ESTABLISHING) {
                session.setParticipantState(userId, ParticipantState.LEFT);
                boolean dropped = CallEndReason.fromWire(reason) == CallEndReason.DISCONNECT;
                finish(session, dropped ? IMCallResult.FAILED : IMCallResult.CANCELED);
            } else if (session.participantState(userId) == ParticipantState.CONNECTED) {
                // 振铃期媒体先行的一方退了房：回到「已接受、未在媒体」，胜负仍由意图/超时裁决
                session.setParticipantState(userId, ParticipantState.ACCEPTED);
            }
            return session;
        });
    }

    // ---------------- 内部 ----------------

    /** 双方都 CONNECTED 时推进 ACTIVE（幂等）；返回是否发生了推进。 */
    private boolean promoteIfAllConnected(CallSession session) {
        if (session.getState().terminal() || session.getState() == State.ACTIVE || !session.allConnected()) {
            return false;
        }
        session.cancelTimeouts();
        session.setState(State.ACTIVE);
        session.setAnswerTime(LocalDateTime.now());
        // ACTIVE 兜底：最长时长到期强制收敛，防双方 leave 事件都丢失时会话永久挂起
        session.setActiveTimeout(scheduler.schedule(
                () -> onActiveTimeout(session.getRoomId(), session), maxActiveDurationMs, TimeUnit.MILLISECONDS));
        broadcastState(session);
        log.info("通话接通: event=live.call action=connect status=success roomId={} seq={}",
                session.getRoomId(), session.getSeq());
        return true;
    }

    /**
     * 终结会话：给定权威 {@link IMCallResult}、广播 ENDED、落 CDR + 通话记录气泡、
     * 留墓碑（迟到意图拿 {@code ended}）并定时清理。
     */
    private void finish(CallSession session, IMCallResult result) {
        session.cancelTimeouts();
        session.setState(State.ENDED);
        session.setEndResult(result);
        session.setEndTime(LocalDateTime.now());
        // 释放忙线占位（条件清除：仅当仍指向本会话；忙线瞬时会话未登记过，天然 no-op）
        releaseParticipants(session);
        broadcastState(session);
        log.info("通话结束: event=live.call action=end status=success roomId={} result={} everActive={} durationSec={}",
                session.getRoomId(), result, session.everActive(), durationSecOf(session));

        CallSnapshot snapshot = snapshotOf(session);
        callRecordArchiver.archive(snapshot);
        callMessageNotifier.notifyCallEnded(snapshot, result);

        String roomId = session.getRoomId();
        // 墓碑清理与登记清理同临界区、且仅当墓碑仍是本会话：同 roomId 在保留期内已重呼（新会话已重新
        // register），旧墓碑到期不得误删新会话的 Redis 登记，否则新通话跨实例入会鉴权/归档去重失效
        scheduler.schedule(() -> sessions.compute(roomId, (id, current) -> {
            if (current != session) {
                return current;
            }
            participantRegistry.unregister(roomId);
            return null;
        }), endedRetentionMs, TimeUnit.MILLISECONDS);
    }

    /** 守卫通用前置（会话存在、操作者是参与者、未终结），转移本体在临界区内执行。 */
    private CallControlAck transition(String roomId, String actorId, String requestId, String op,
                                      java.util.function.Function<CallSession, CallControlAck> body) {
        if (isBlank(roomId) || isBlank(actorId)) {
            return CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "参数不完整");
        }
        AtomicReference<CallControlAck> ack = new AtomicReference<>();
        sessions.compute(roomId, (id, session) -> {
            if (session == null) {
                ack.set(CallControlAck.rejected(CallControlAck.CODE_NOT_FOUND, "会话不存在"));
                return null;
            }
            if (session.getState().terminal()) {
                ack.set(CallControlAck.rejected(CallControlAck.CODE_ENDED, "会话已结束"));
                return session;
            }
            if (!session.isParticipant(actorId)) {
                ack.set(CallControlAck.rejected(CallControlAck.CODE_FORBIDDEN, "非会话参与者"));
                return session;
            }
            ack.set(body.apply(session));
            return session;
        });
        CallControlAck result = ack.get();
        if (!result.isAccepted()) {
            log.info("通话意图被拒: event=live.call action={} status=rejected roomId={} actorId={} code={} requestId={}",
                    op, roomId, actorId, result.getCode(), requestId);
        }
        return result;
    }

    /** 振铃超时（服务端计时）：仍未接听 → ENDED(no_answer)。 */
    private void onRingTimeout(String roomId, CallSession expected) {
        sessions.computeIfPresent(roomId, (id, session) -> {
            if (session != expected || session.getState().terminal()
                    || (session.getState() != State.INVITING && session.getState() != State.RINGING)) {
                return session;
            }
            session.setParticipantState(session.getCalleeId(), ParticipantState.TIMEOUT);
            finish(session, IMCallResult.NO_ANSWER);
            return session;
        });
    }

    /** 接通超时：accept 后媒体迟迟未会合 → ENDED(failed)。 */
    private void onConnectTimeout(String roomId, CallSession expected) {
        sessions.computeIfPresent(roomId, (id, session) -> {
            if (session != expected || session.getState() != State.ESTABLISHING) {
                return session;
            }
            finish(session, IMCallResult.FAILED);
            return session;
        });
    }

    /** ACTIVE 最长时长到期：仍在通话中 → ENDED(failed)，释放忙线与登记（正常挂断早已撤销此任务）。 */
    private void onActiveTimeout(String roomId, CallSession expected) {
        sessions.computeIfPresent(roomId, (id, session) -> {
            if (session != expected || session.getState() != State.ACTIVE) {
                return session;
            }
            log.warn("通话超过最长时长强制结束: event=live.call action=active-timeout status=forced roomId={} maxActiveDurationMs={}",
                    roomId, maxActiveDurationMs);
            finish(session, IMCallResult.FAILED);
            return session;
        });
    }

    /** 广播当前状态：seq 自增一次、全员同帧。必须在临界区内调用。 */
    private void broadcastState(CallSession session) {
        long seq = session.nextSeq();
        for (String userId : session.participantsView().keySet()) {
            broadcaster.send(userId, frameFor(session, seq));
        }
    }

    /** 向单人重发当前状态（seq 不递增——重发非转移）。必须在临界区内调用。 */
    private void sendStateTo(CallSession session, String userId) {
        broadcaster.send(userId, frameFor(session, session.getSeq()));
    }

    private IMCallState frameFor(CallSession session, long seq) {
        List<IMCallState.Participant> participants = session.participantsView().entrySet().stream()
                .map(e -> new IMCallState.Participant(e.getKey(), e.getValue().name()))
                .toList();
        return IMCallState.builder()
                .roomId(session.getRoomId())
                .callId(session.getCallId())
                .seq(seq)
                .sessionState(session.getState().name())
                .participants(participants)
                .initiatorId(session.getCallerId())
                .mediaType(session.getMediaType())
                .endReason(session.getEndResult() == null ? null : session.getEndResult().getCode())
                .timestamp(System.currentTimeMillis())
                .build();
    }

    /** 由会话状态组装 CDR 快照（口径与 CallRoomManager.buildSnapshot 对齐，result 由状态机给定）。 */
    private CallSnapshot snapshotOf(CallSession s) {
        boolean active = s.everActive();
        int durationSec = durationSecOf(s);
        short status = s.getEndResult() == IMCallResult.COMPLETED ? (short) 0
                : s.getEndResult() == IMCallResult.FAILED ? (short) 2 : (short) 1;

        List<CallSnapshot.Participant> participants = new ArrayList<>();
        for (Map.Entry<String, ParticipantState> e : s.participantsView().entrySet()) {
            participants.add(new CallSnapshot.Participant(
                    e.getKey(), s.getCreatedAt(), s.getEndTime(),
                    e.getValue() == ParticipantState.LEFT || e.getValue() == ParticipantState.CONNECTED
                            ? durationSec : 0,
                    leaveReasonOf(s, e.getKey(), e.getValue())));
        }
        return new CallSnapshot(
                s.getRoomId(),
                PROVIDER,
                (short) 1,
                s.getMediaType(),
                s.getCallerId(),
                Stream.of(s.getCallerId(), s.getCalleeId()).toList(),
                active ? 2 : 1,
                s.getCreatedAt(),
                s.getEndTime(),
                durationSec,
                status,
                participants);
    }

    /** 参与者的 CDR 离开原因（wire 与 {@link CallEndReason} 对齐）。 */
    private String leaveReasonOf(CallSession s, String userId, ParticipantState state) {
        return switch (state) {
            case REJECTED -> CallEndReason.REJECT.wire();
            case TIMEOUT -> CallEndReason.TIMEOUT.wire();
            case LEFT -> s.everActive() ? CallEndReason.HANGUP.wire()
                    : s.isCaller(userId) ? CallEndReason.CANCEL.wire() : CallEndReason.REJECT.wire();
            default -> CallEndReason.NORMAL.wire();
        };
    }

    private int durationSecOf(CallSession s) {
        if (!s.everActive() || s.getEndTime() == null) {
            return 0;
        }
        return (int) Math.max(0, Duration.between(s.getAnswerTime(), s.getEndTime()).getSeconds());
    }

    private void releaseParticipants(CallSession session) {
        activeRoomByUser.remove(session.getCallerId(), session.getRoomId());
        activeRoomByUser.remove(session.getCalleeId(), session.getRoomId());
    }

    /** 生成自描述 1:1 房间号 {@code call-p2p-<media>-<uuid>}（仅在主叫未携带时兜底；与客户端 newP2PRoomId 同口径）。 */
    private static String newRoomId(String mediaType) {
        return Constants.P2P_ROOM_PREFIX + normalizeMediaType(mediaType) + "-" + UUID.randomUUID();
    }

    private static String normalizeMediaType(String mediaType) {
        return "voice".equalsIgnoreCase(mediaType) ? "voice" : "video";
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }
}
