package com.xy.lucky.live.room;

import com.xy.lucky.live.entity.Room;
import com.xy.lucky.live.entity.User;
import com.xy.lucky.live.media.MediaSessionService;
import com.xy.lucky.live.persistence.CallMessageNotifier;
import com.xy.lucky.live.persistence.CallRecordArchiver;
import com.xy.lucky.live.persistence.CallSnapshot;
import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 房间生命周期管理：承接加入/离开/断线，房间清空时组装通话记录快照并异步归档。
 * {@code LiveChatServerHandler} 只负责协议分发与广播，房间状态与 CDR 口径都在这里。
 */
@Slf4j
@Component
public class CallRoomManager {

    /** 离开原因。 */
    public static final String REASON_NORMAL = "normal";
    public static final String REASON_TIMEOUT = "timeout";
    public static final String REASON_DISCONNECT = "disconnect";

    private static final short CHAT_TYPE_SINGLE = 1;
    private static final short CHAT_TYPE_GROUP = 2;
    private static final short STATUS_COMPLETED = 0;
    private static final short STATUS_NO_ANSWER = 1;

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();

    @Autowired
    private MediaSessionService mediaSessionService;

    @Autowired
    private CallRecordArchiver callRecordArchiver;

    @Autowired
    private CallMessageNotifier callMessageNotifier;

    public Room getRoom(String roomId) {
        return roomId == null ? null : rooms.get(roomId);
    }

    /** 加入房间：登记成员并累计 CDR 口径，返回房间供 handler 广播。 */
    public Room join(String roomId, String userId, Channel channel, User incoming, String mediaType) {
        Room room = rooms.computeIfAbsent(roomId, Room::new);
        User user = new User(userId, channel);
        user.updateFrom(incoming);
        room.addUser(user);
        room.recordJoin(userId, LocalDateTime.now());
        if (room.getMediaType() == null && mediaType != null && !mediaType.isBlank()) {
            room.setMediaType(mediaType);
        }
        log.info("用户 {} 加入房间 {}（当前 {} 人）", userId, roomId, room.getUsers().size());
        return room;
    }

    /** 主动离开：记录离开、移除成员，房间空则归档并清理。 */
    public LeaveOutcome leave(String roomId, String userId, String reason) {
        Room room = rooms.get(roomId);
        if (room == null) {
            return null;
        }
        room.recordLeave(userId, LocalDateTime.now(), reason);
        room.removeUserById(userId);
        boolean closed = closeIfEmpty(room);
        return new LeaveOutcome(room, userId, closed);
    }

    /** 断线：定位持有该 channel 的成员，按断线原因离开（一条连接可能只在一个房间）。 */
    public List<LeaveOutcome> disconnect(Channel channel) {
        List<LeaveOutcome> outcomes = new ArrayList<>();
        for (Room room : rooms.values()) {
            User target = room.getUsers().stream()
                    .filter(u -> channel.equals(u.getChannel()))
                    .findFirst()
                    .orElse(null);
            if (target == null) {
                continue;
            }
            String userId = target.getUserId();
            room.recordLeave(userId, LocalDateTime.now(), REASON_DISCONNECT);
            room.getUsers().remove(target);
            log.info("用户 {} 断开/超时，离开房间 {}", userId, room.getRoomId());
            boolean closed = closeIfEmpty(room);
            outcomes.add(new LeaveOutcome(room, userId, closed));
        }
        return outcomes;
    }

    /** 房间空 → 组装快照：异步归档 CDR + 往会话下发通话记录消息，然后移除房间。返回是否关闭。 */
    private boolean closeIfEmpty(Room room) {
        if (!room.isEmpty()) {
            return false;
        }
        try {
            CallSnapshot snapshot = buildSnapshot(room, LocalDateTime.now());
            callRecordArchiver.archive(snapshot);   // CDR：运营/审计
            callMessageNotifier.notifyCallEnded(snapshot); // 会话气泡：用户可见
        } catch (Exception e) {
            log.warn("组装通话记录失败（不影响通话）: roomId={}, err={}", room.getRoomId(), e.getMessage());
        }
        rooms.remove(room.getRoomId());
        return true;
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
                mediaSessionService.activeProvider(),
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

    /** 1:1 房间号口径 p2p-<两 id 字典序>。 */
    private boolean isSingleRoom(String roomId) {
        return roomId != null && roomId.startsWith("p2p-");
    }

    /** 离开结果：受影响房间、离开者、房间是否已关闭。供 handler 广播离开消息。 */
    public record LeaveOutcome(Room room, String userId, boolean roomClosed) {
    }
}
