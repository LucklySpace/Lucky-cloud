package com.xy.lucky.system.function.call.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class CallAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private CallAdminVo() {
    }

    @Schema(description = "通话记录")
    public record Record(
            @Schema(description = "记录ID") Long id,
            @Schema(description = "房间ID") String roomId,
            @Schema(description = "媒体后端") String provider,
            @Schema(description = "通话类型：1单聊/2群聊") Short chatType,
            @Schema(description = "发起人ID") Long initiatorId,
            @Schema(description = "参与者ID列表") Object participantIds,
            @Schema(description = "峰值参与人数") Integer participantCount,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "开始时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime startTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "结束时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime endTime,
            @Schema(description = "通话时长（秒）") Integer durationSec,
            @Schema(description = "状态：0已完成/1未接通/2异常结束") Short status,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }

    @Schema(description = "通话参与者")
    public record Participant(
            @Schema(description = "记录ID") Long id,
            @Schema(description = "通话记录ID") Long callRecordId,
            @Schema(description = "房间ID") String roomId,
            @Schema(description = "用户ID") Long userId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "加入时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime joinTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "离开时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime leaveTime,
            @Schema(description = "在房时长（秒）") Integer durationSec,
            @Schema(description = "离开原因") String leaveReason,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }
}
