package com.xy.lucky.system.function.message.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class MessageAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private MessageAdminVo() {
    }

    @Schema(description = "私聊消息")
    public record PrivateMessage(
            @Schema(description = "消息ID") Long messageId,
            @Schema(description = "会话ID") Long sessionId,
            @Schema(description = "发送用户ID") Long fromId,
            @Schema(description = "接收用户ID") Long toId,
            @Schema(description = "消息内容类型") Integer messageContentType,
            @Schema(description = "消息内容") Object message,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "消息时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime messageTime,
            @Schema(description = "消息序列") Long sequence,
            @Schema(description = "客户端临时消息ID") String messageTempId,
            @Schema(description = "回复消息ID") Long replyToMessageId,
            @Schema(description = "扩展信息") Object extra,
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

    @Schema(description = "群聊消息")
    public record GroupMessage(
            @Schema(description = "消息ID") Long messageId,
            @Schema(description = "会话ID") Long sessionId,
            @Schema(description = "发送用户ID") Long fromId,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "消息内容类型") Integer messageContentType,
            @Schema(description = "消息内容") Object message,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "消息时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime messageTime,
            @Schema(description = "消息序列") Long sequence,
            @Schema(description = "客户端临时消息ID") String messageTempId,
            @Schema(description = "回复消息ID") Long replyToMessageId,
            @Schema(description = "扩展信息") Object extra,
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

    @Schema(description = "会话")
    public record Session(
            @Schema(description = "会话ID") Long sessionId,
            @Schema(description = "聊天类型：1单聊/2群聊") Short chatType,
            @Schema(description = "用户A") Long userAId,
            @Schema(description = "用户B") Long userBId,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "会话状态") Short sessionStatus,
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

    @Schema(description = "离线消息")
    public record OfflineMessage(
            @Schema(description = "记录ID") Long id,
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "消息ID") Long messageId,
            @Schema(description = "投递载荷") Object payload,
            @Schema(description = "投递状态") Short deliveryStatus,
            @Schema(description = "锁令牌") String lockToken,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "锁过期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lockedUntil,
            @Schema(description = "投递次数") Integer attempts,
            @Schema(description = "最后错误") String lastError,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createdTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "过期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime expireTime,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "审计创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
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

    @Schema(description = "消息出站事件")
    public record Outbox(
            @Schema(description = "事件ID") Long id,
            @Schema(description = "消息ID") Long messageId,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "投递载荷") Object payload,
            @Schema(description = "交换机") String exchange,
            @Schema(description = "路由键") String routingKey,
            @Schema(description = "投递次数") Integer attempts,
            @Schema(description = "出站状态") Short outboxStatus,
            @Schema(description = "最后错误") String lastError,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "下次重试时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime nextTryTime,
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
