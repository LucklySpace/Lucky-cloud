package com.xy.lucky.system.function.notice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class NoticeAdminRequest {
    private NoticeAdminRequest() {
    }

    @Schema(description = "保存系统通知")
    public record SaveNotice(
            @Schema(description = "通知 ID，新增时为空") Long noticeId,
            @Schema(description = "通知类型") Short noticeType,
            @Schema(description = "标题") String title,
            @Schema(description = "内容") String content,
            @Schema(description = "业务载荷") Object payload,
            @Schema(description = "优先级") Short priority,
            @Schema(description = "通知状态") Short noticeStatus,
            @JsonFormat(pattern = NoticeAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "发布时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime publishTime,
            @JsonFormat(pattern = NoticeAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "过期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime expireTime
    ) {
    }

    @Schema(description = "保存系统消息")
    public record SaveSystemMessage(
            @Schema(description = "消息 ID，新增时为空") Long messageId,
            @Schema(description = "接收用户 ID") Long toId,
            @Schema(description = "消息内容类型") Integer messageContentType,
            @Schema(description = "消息内容") Object message,
            @JsonFormat(pattern = NoticeAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "消息时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime messageTime,
            @Schema(description = "客户端临时消息 ID") String messageTempId,
            @Schema(description = "扩展信息") Object extra
    ) {
    }

    @Schema(description = "批量删除通知记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
