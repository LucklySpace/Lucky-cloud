package com.xy.lucky.system.function.livekit.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class LivekitAdminRequest {
    private LivekitAdminRequest() {
    }

    @Schema(description = "保存 LiveKit 房间")
    public record SaveRoom(
            @Schema(description = "主键，新增时为空") Long id,
            @Schema(description = "房间名称") String roomName,
            @Schema(description = "LiveKit 房间 SID") String roomSid,
            @Schema(description = "房间类型") Short roomType,
            @Schema(description = "房间状态") Short roomStatus,
            @Schema(description = "当前成员数") Integer participantCount,
            @Schema(description = "最大成员数") Integer maxParticipants,
            @Schema(description = "录制状态") Short recordingStatus,
            @JsonFormat(pattern = LivekitAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "开始时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime startedAt,
            @JsonFormat(pattern = LivekitAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "结束时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime endedAt,
            @Schema(description = "元数据") String metadata
    ) {
    }

    @Schema(description = "批量删除 LiveKit 房间记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "房间记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
