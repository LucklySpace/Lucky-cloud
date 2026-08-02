package com.xy.lucky.live.room;

import com.xy.lucky.live.call.CallSessionManager;
import com.xy.lucky.live.constant.CallEndReason;
import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.entity.Room;
import com.xy.lucky.live.entity.User;
import com.xy.lucky.live.persistence.CallMessageNotifier;
import com.xy.lucky.live.persistence.CallRecordArchiver;
import com.xy.lucky.live.persistence.CallSnapshot;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static com.xy.lucky.live.media.MediaSessionService.PROVIDER;

/**
 * 房间生命周期管理：承接加入/离开/断线，房间清空时组装通话记录快照并异步归档。
 * {@code LiveChatServerHandler} 只负责协议分发与广播，房间状态与 CDR 口径都在这里。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallRoomManager {

    /** 离开原因——唯一权威定义见 {@link CallEndReason}，这里仅保留兼容别名。 */
    public static final String REASON_NORMAL = CallEndReason.NORMAL.wire();
    public static final String REASON_TIMEOUT = CallEndReason.TIMEOUT.wire();
    public static final String REASON_DISCONNECT = CallEndReason.DISCONNECT.wire();

    // 会话类型
    private static final short CHAT_TYPE_SINGLE = 1;
    private static final short CHAT_TYPE_GROUP = 2;

    // 状态码
    private static final short STATUS_COMPLETED = 0;
    private static final short STATUS_NO_ANSWER = 1;

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();

    /** 当前活跃通话房间数（供 Prometheus 指标导出）。 */
    public int activeRoomCount() {
        return rooms.size();
    }

    private final CallRecordArchiver callRecordArchiver;

    private final CallMessageNotifier callMessageNotifier;

    /**
     * 权威呼叫会话。媒体面的 join/leave 喂给它驱动参与者 CONNECTED/LEFT；
     * 会话接管的房间（{@link CallSessionManager#ownsRoom}）由状态机在 ENDED 时统一落
     * CDR + 通话记录气泡，这里的空房归档要让位，否则一通电话记两笔。
     * 依赖单向（session manager 不回指此类），无环。
     */
    private final CallSessionManager callSessionManager;
    private final com.xy.lucky.live.call.CallMediaEventBus callMediaEventBus;

    public Room getRoom(String roomId) {
        return roomId == null ? null : rooms.get(roomId);
    }

    /**
     * 连接当前所在房间（join 时绑定）。断开清理由此 O(1) 定位，替代旧实现「遍历所有房间×成员找 channel」
     * 的全量扫描。此 attr 只是提示：leave 后不清（后续 disconnect 经成员/channel 比对自然 no-op）。
     */
    public static final AttributeKey<String> ROOM_ID_ATTR = AttributeKey.valueOf("live.room.id");

    /**
     * 加入房间。<b>整个成员变更在 {@code rooms.compute} 内完成</b>（ConcurrentHashMap 按 key 串行），
     * 与「最后一人离开 → 归档 → 删房」原子互斥——否则并发时新加入者会落进刚被归档删除的孤儿房间
     * （p2p 下「主叫取消的同时被叫接听」正好踩这个窗口）。
     *
     * <p>同账号重连/换端：旧实现里 {@code Set<User>} 按 userId 判等，重连的新 channel 会被静默丢弃
     * （新连接收不到任何广播、旧死连接超时时还会把人误踢）。现改为<b>接管</b>：更新既有成员的 channel，
     * 旧 channel 迟到的断开经 {@link #disconnect} 的 channel 比对不再误踢。</p>
     *
     * <p>同一连接改 JOIN 其它房间（协议约定一条连接至多在一个房间）：先退出旧房，
     * 结果随 {@link JoinOutcome#previousRoomLeave()} 返回给 handler 广播。</p>
     */
    public JoinOutcome join(String roomId, String userId, Channel channel, User incoming, String mediaType) {
        String previousRoomId = channel.attr(ROOM_ID_ATTR).getAndSet(roomId);
        LeaveOutcome previousLeave = null;
        if (previousRoomId != null && !previousRoomId.equals(roomId)) {
            previousLeave = leaveInternal(previousRoomId, userId, REASON_NORMAL, channel);
        }

        Room joined = rooms.compute(roomId, (id, room) -> {
            if (room == null) {
                room = new Room(id);
            }
            User existing = room.getUserById(userId);
            if (existing != null) {
                existing.updateChannel(channel);
                existing.updateFrom(incoming);
            } else {
                User user = new User(userId, channel);
                user.updateFrom(incoming);
                room.addUser(user);
            }
            room.recordJoin(userId, LocalDateTime.now());
            if (room.getMediaType() == null && mediaType != null && !mediaType.isBlank()) {
                room.setMediaType(mediaType);
            }
            return room;
        });
        log.info("用户加入媒体房间: event=live.room action=join status=success roomId={} userId={} memberCount={}",
                roomId, userId, joined.getUsers().size());
        // 临界区外通知权威会话。多实例:事件经总线按 roomId 回环到分区 owner 实例的状态机
        // (本实例未必持有该会话;Rabbit 单实例模式退化为直调,见 CallMediaEventBus)
        callMediaEventBus.mediaJoined(roomId, userId);
        return new JoinOutcome(joined, previousLeave);
    }

    /** 主动离开：记录离开、移除成员，房间空则归档并清理。非成员/房间不存在返回 null。 */
    public LeaveOutcome leave(String roomId, String userId, String reason) {
        return leaveInternal(roomId, userId, reason, null);
    }

    /**
     * 断线：按 channel 上绑定的房间提示 O(1) 定位并离开。
     * 经 {@link #leaveInternal} 的 channel 比对，旧连接迟到的断开不会误踢已重连（channel 已接管）的成员。
     */
    public LeaveOutcome disconnect(Channel channel, String userId) {
        String roomId = channel.attr(ROOM_ID_ATTR).getAndSet(null);
        if (roomId == null || userId == null) {
            return null;
        }
        LeaveOutcome outcome = leaveInternal(roomId, userId, REASON_DISCONNECT, channel);
        if (outcome != null) {
            log.info("用户断开媒体房间: event=live.room action=disconnect status=success roomId={} userId={} roomClosed={}",
                    roomId, userId, outcome.roomClosed());
        }
        return outcome;
    }

    /**
     * 离开的唯一实现。整个「移除成员 → 空则归档并删房」在 {@code rooms.compute} 内原子完成，
     * 与并发 join 互斥（见 {@link #join}）。
     *
     * @param expectedChannel 非 null 时仅当成员当前 channel 与之相同才移除——用于断线清理，
     *                        防止旧连接迟到的关闭把已经用新连接重连上来的成员误踢出房间。
     */
    private LeaveOutcome leaveInternal(String roomId, String userId, String reason, Channel expectedChannel) {
        AtomicReference<LeaveOutcome> outcome = new AtomicReference<>();
        rooms.compute(roomId, (id, room) -> {
            if (room == null) {
                return null;
            }
            User user = room.getUserById(userId);
            if (user == null || (expectedChannel != null && user.getChannel() != expectedChannel)) {
                return room; // 非成员，或成员已被新连接接管：no-op
            }
            room.recordLeave(userId, LocalDateTime.now(), reason);
            room.getUsers().remove(user);
            if (!room.isEmpty()) {
                outcome.set(new LeaveOutcome(room, userId, false));
                return room;
            }
            archiveQuietly(room);
            outcome.set(new LeaveOutcome(room, userId, true));
            return null; // compute 返回 null 即从表中移除——删房与归档同处临界区
        });
        LeaveOutcome result = outcome.get();
        if (result != null) {
            // 成员真正离开才通知（非成员/channel 已接管的 no-op 不算）；同 join，经总线回环到分区 owner
            callMediaEventBus.mediaLeft(roomId, userId, reason);
        }
        return result;
    }

    /** 空房收尾：组装快照 → 异步归档 CDR + 下发通话记录消息。任何失败只告警，不影响信令。 */
    private void archiveQuietly(Room room) {
        if (callSessionManager.ownsRoom(room.getRoomId())) {
            // 权威会话接管的通话：CDR 与气泡由状态机在 ENDED 时统一落，媒体房间只管媒体
            log.debug("媒体房间跳过归档: event=live.room action=archive status=skipped roomId={} reason=owned_by_call_session",
                    room.getRoomId());
            return;
        }
        try {
            CallSnapshot snapshot = buildSnapshot(room, LocalDateTime.now());
            callRecordArchiver.archive(snapshot);   // CDR：运营/审计
            callMessageNotifier.notifyCallEnded(snapshot); // 会话气泡：用户可见
        } catch (Exception e) {
            log.warn("组装通话记录失败: event=live.room action=archive status=degraded roomId={} reason={}",
                    room.getRoomId(), e.getMessage());
        }
    }

    /** 由房间累计状态组装不可变 CDR 快照。 */
    private CallSnapshot buildSnapshot(Room room, LocalDateTime endTime) {
        LocalDateTime start = room.getStartTime() != null ? room.getStartTime() : endTime;
        int durationSec = (int) Math.max(0, Duration.between(start, endTime).getSeconds());
        short chatType = isSingleRoom(room.getRoomId()) ? CHAT_TYPE_SINGLE : CHAT_TYPE_GROUP;
        // 从未有第 2 人加入（对端未接）→ 未接通；否则已完成
        short status = room.getPeakParticipantCount() >= 2 ? STATUS_COMPLETED : STATUS_NO_ANSWER;

        List<String> participantIds = new ArrayList<>(room.getParticipantSessions().keySet());
        List<CallSnapshot.Participant> participants = new ArrayList<>();
        for (Room.ParticipantSession ps : room.getParticipantSessions().values()) {
            LocalDateTime leave = ps.getLeaveTime() != null ? ps.getLeaveTime() : endTime;
            int pDuration = (int) Math.max(0, Duration.between(ps.getJoinTime(), leave).getSeconds());
            participants.add(new CallSnapshot.Participant(
                    ps.getUserId(), ps.getJoinTime(), ps.getLeaveTime(), pDuration,
                    ps.getLeaveReason() != null ? ps.getLeaveReason() : REASON_NORMAL));
        }

        return new CallSnapshot(
                room.getRoomId(),
                PROVIDER,
                chatType,
                room.getMediaType(),
                room.getInitiatorId(),
                participantIds,
                room.getPeakParticipantCount(),
                start,
                endTime,
                durationSec,
                status,
                participants);
    }

    /** 1:1 房间号口径 {@code call-p2p-<uuid>}（群房间号为 groupId 数值）。 */
    private boolean isSingleRoom(String roomId) {
        return roomId != null && roomId.startsWith(Constants.P2P_ROOM_PREFIX);
    }

    /** 离开结果：受影响房间、离开者、房间是否已关闭。供 handler 广播离开消息。 */
    public record LeaveOutcome(Room room, String userId, boolean roomClosed) {
    }

    /**
     * 加入结果：目标房间 + 同连接改房时旧房的离开结果（无则 null）。
     * handler 据 {@code previousRoomLeave} 向旧房广播离开，保证花名册不悬空。
     */
    public record JoinOutcome(Room room, LeaveOutcome previousRoomLeave) {
    }
}
