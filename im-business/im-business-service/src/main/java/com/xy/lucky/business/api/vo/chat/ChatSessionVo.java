package com.xy.lucky.business.api.vo.chat;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 会话列表/详情响应。
 * <p>雪花 ID（chatId/sessionId/ownerId/toId/id）以字符串序列化，避免 JS 端 64 位精度丢失。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "会话视图响应")
public class ChatSessionVo implements Serializable {

    @Schema(description = "会话视图 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long chatId;

    @Schema(description = "底层 session 主键（消息历史拉取使用）")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long sessionId;

    @Schema(description = "消息类型编码：1000 单聊，1001 群聊")
    private Integer chatType;

    @Schema(description = "当前用户 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long ownerId;

    @Schema(description = "对端 ID：单聊为用户 ID，群聊为群 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long toId;

    @Schema(description = "免打扰 0/1")
    private Integer isMute;

    @Schema(description = "置顶 0/1")
    private Integer isTop;

    @Schema(description = "最后消息序列")
    private Long sequence;

    @Schema(description = "未读条数")
    private Integer unread;

    @Schema(description = "展示名称")
    private String name;

    @Schema(description = "展示头像")
    private String avatar;

    @Schema(description = "展示对象 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @Schema(description = "最后一条消息摘要")
    private Object message;

    @Schema(description = "最后一条消息内容类型")
    private Integer messageContentType;

    @Schema(description = "最后一条消息时间（毫秒时间戳）")
    private Long messageTime;

    @Schema(description = "消息草稿")
    private String draft;
}
