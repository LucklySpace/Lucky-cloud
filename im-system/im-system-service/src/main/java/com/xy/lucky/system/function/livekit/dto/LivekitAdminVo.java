package com.xy.lucky.system.function.livekit.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class LivekitAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private LivekitAdminVo() {
    }

    @Schema(description = "LiveKit 房间")
    public record Room(
            @Schema(description = "主键") Long id,
            @Schema(description = "房间名称") String roomName,
            @Schema(description = "LiveKit 房间 SID") String roomSid,
            @Schema(description = "房间类型") Short roomType,
            @Schema(description = "房间状态") Short roomStatus,
            @Schema(description = "当前成员数") Integer participantCount,
            @Schema(description = "最大成员数") Integer maxParticipants,
            @Schema(description = "录制状态") Short recordingStatus,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "开始时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime startedAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "结束时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime endedAt,
            @Schema(description = "元数据") String metadata,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted
    ) {
    }
}
