package com.xy.lucky.business.domain.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 会话视图，聚合用户会话、对端资料与最后一条消息摘要。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "会话视图")
public class ChatVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "会话视图 ID")
    private Long chatId;

    @Schema(description = "消息类型编码，1000 表示单聊，1001 表示群聊")
    private Integer chatType;

    @Schema(description = "当前用户 ID")
    private Long ownerId;

    @Schema(description = "会话对端 ID，单聊时为用户 ID，群聊时为群 ID")
    private Long toId;

    @Schema(description = "是否免打扰，0 否，1 是")
    private Integer isMute;

    @Schema(description = "是否置顶，0 否，1 是")
    private Integer isTop;

    @Schema(description = "会话最后消息序列")
    private Long sequence;

    @Schema(description = "未读消息数")
    private Long unreadCount;

    @Schema(description = "会话显示名称")
    private String name;

    @Schema(description = "会话显示头像")
    private String avatar;

    @Schema(description = "兼容旧前端的未读标记字段")
    private Integer unread;

    @Schema(description = "展示对象 ID，单聊时为用户 ID，群聊时为群 ID")
    private Long id;

    @Schema(description = "最后一条消息内容")
    private Object message;

    @Schema(description = "最后一条消息内容类型")
    private Integer messageContentType;

    @Schema(description = "最后一条消息时间")
    private LocalDateTime messageTime;

}
