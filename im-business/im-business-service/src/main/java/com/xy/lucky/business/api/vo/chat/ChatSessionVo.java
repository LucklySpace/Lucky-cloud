package com.xy.lucky.business.api.vo.chat;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 会话列表/详情 API 响应（与 {@link com.xy.lucky.business.domain.vo.ChatVo} 字段对齐）。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "会话视图响应")
public class ChatSessionVo implements Serializable {

    @Schema(description = "会话视图 ID")
    private Long chatId;

    @Schema(description = "消息类型编码：1000 单聊，1001 群聊")
    private Integer chatType;

    @Schema(description = "当前用户 ID")
    private Long ownerId;

    @Schema(description = "对端 ID：单聊为用户 ID，群聊为群 ID")
    private Long toId;

    @Schema(description = "免打扰 0/1")
    private Integer isMute;

    @Schema(description = "置顶 0/1")
    private Integer isTop;

    @Schema(description = "最后消息序列")
    private Long sequence;

    @Schema(description = "未读条数")
    private Long unreadCount;

    @Schema(description = "展示名称")
    private String name;

    @Schema(description = "展示头像")
    private String avatar;

    @Schema(description = "兼容字段：未读标记")
    private Integer unread;

    @Schema(description = "展示对象 ID")
    private Long id;

    @Schema(description = "最后一条消息摘要")
    private Object message;

    @Schema(description = "最后一条消息内容类型")
    private Integer messageContentType;

    @Schema(description = "最后一条消息时间")
    private LocalDateTime messageTime;
}
