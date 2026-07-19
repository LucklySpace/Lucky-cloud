package com.xy.lucky.live.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 房间状态：既是信令的成员视图，也累积通话记录（CDR）所需的口径
 * （开始时间、发起人、峰值人数、每个参与者的进出时间戳）。
 */
@Getter
@Setter
public class Room {

    /** 房间 ID。 */
    private final String roomId;

    /** 当前布局模式。 */
    private LayoutMode layoutMode;

    /** 房间内参与者（并发安全）。 */
    private final Set<User> users = ConcurrentHashMap.newKeySet();

    /** 是否有人在屏幕共享。 */
    private boolean screenShared;

    /** 房主（主持人）ID，可选。 */
    private String hostId;

    // ---------------- CDR 累计状态 ----------------
    /** 通话开始（首个加入时间，服务端时钟）。 */
    private LocalDateTime startTime;

    /** 发起人（首个加入者）。 */
    private String initiatorId;

    /** 媒体类型：video / voice（首个加入者的 join 报文决定），供通话记录气泡选图标。 */
    private String mediaType;

    /** 峰值参与人数。 */
    private int peakParticipantCount;

    /** userId -> 进出会话（记录 join/leave/离开原因），供 CDR 明细。 */
    private final Map<String, ParticipantSession> participantSessions = new ConcurrentHashMap<>();

    public Room(String roomId) {
        this.roomId = roomId;
    }

    public User getUserById(String userId) {
        if (userId == null) {
            return null;
        }
        return users.stream().filter(u -> userId.equals(u.getUserId())).findFirst().orElse(null);
    }

    public boolean addUser(User user) {
        if (user == null || user.getUserId() == null) {
            return false;
        }
        return users.add(user);
    }

    public boolean removeUserById(String userId) {
        User user = getUserById(userId);
        return user != null && users.remove(user);
    }

    public boolean isEmpty() {
        return users.isEmpty();
    }

    /** 成员集合的只读快照。 */
    public Set<User> snapshotUsers() {
        return Collections.unmodifiableSet(new HashSet<>(users));
    }

    /** 记录一次加入：填开始时间/发起人，累计峰值，登记参与者进出会话。 */
    public void recordJoin(String userId, LocalDateTime now) {
        if (userId == null) {
            return;
        }
        if (startTime == null) {
            startTime = now;
        }
        if (initiatorId == null) {
            initiatorId = userId;
        }
        ParticipantSession session = participantSessions.computeIfAbsent(userId, id -> new ParticipantSession(id, now));
        if (session.getLeaveTime() != null) {
            // 离开后重进（房间未散）：重开会话段，否则 recordLeave 的幂等会忽略最终离开，CDR 少记一段。
            // joinTime 保留首次；时长因此包含中途离开的间隙——CDR 粒度是参与者级，接受此近似。
            session.setLeaveTime(null);
            session.setLeaveReason(null);
        }
        peakParticipantCount = Math.max(peakParticipantCount, users.size());
    }

    /** 记录一次离开：补齐该参与者的离开时间与原因（幂等，只记第一次）。 */
    public void recordLeave(String userId, LocalDateTime now, String reason) {
        ParticipantSession session = participantSessions.get(userId);
        if (session != null && session.getLeaveTime() == null) {
            session.setLeaveTime(now);
            session.setLeaveReason(reason);
        }
    }

    /** 单个参与者的进出会话（可变，仅在房间生命周期内累积）。 */
    @Getter
    @Setter
    public static class ParticipantSession {
        private final String userId;
        private final LocalDateTime joinTime;
        private LocalDateTime leaveTime;
        private String leaveReason;

        public ParticipantSession(String userId, LocalDateTime joinTime) {
            this.userId = userId;
            this.joinTime = joinTime;
        }
    }

    public enum LayoutMode {
        GRID, SPEAKER, RIGHT_LIST
    }
}
