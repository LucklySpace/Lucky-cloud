package com.xy.lucky.message.api.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 单条消息 API 视图（与持久化 {@link com.xy.lucky.domain.po.ImMessagePo} 对齐的可公开字段，
 * 避免直接将 ORM 对象暴露给网关契约）。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "消息记录")
public class MessageRecordVo implements Serializable {

    @Schema(description = "消息 ID")
    private Long messageId;

    @Schema(description = "会话 ID")
    private Long sessionId;

    @Schema(description = "发送方用户 ID")
    private Long fromUserId;

    @Schema(description = "消息内容类型编码")
    private Integer messageType;

    @Schema(description = "消息体（结构由业务类型决定）")
    private Object messageBody;

    @Schema(description = "服务端消息时间（UTC）")
    private LocalDateTime messageTime;

    @Schema(description = "会话内单调序列号")
    private Long sequence;

    @Schema(description = "客户端消息临时 ID")
    private String clientMessageId;

    @Schema(description = "被回复的消息 ID")
    private Long replyToMessageId;

    @Schema(description = "扩展字段")
    private Object ext;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
