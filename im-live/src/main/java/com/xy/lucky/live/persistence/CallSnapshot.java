package com.xy.lucky.live.persistence;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 通话结束时的不可变快照，供 {@link CallRecordArchiver} 异步落库——
 * 与 Room 解耦，避免归档线程读到已被复用/清理的房间状态。
 */
public record CallSnapshot(
        String roomId,
        String provider,
        short chatType,           // 1=单聊 2=群聊
        String mediaType,         // video / voice（供通话记录气泡选图标）
        String initiatorId,
        List<String> participantIds,
        int peakParticipantCount,
        LocalDateTime startTime,
        LocalDateTime endTime,
        int durationSec,
        short status,             // 0=已完成 1=未接通 2=异常结束
        List<Participant> participants
) {
    public record Participant(
            String userId,
            LocalDateTime joinTime,
            LocalDateTime leaveTime,
            int durationSec,
            String leaveReason
    ) {
    }
}
