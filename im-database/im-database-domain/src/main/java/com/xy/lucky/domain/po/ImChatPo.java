package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户聊天会话信息")
@TableName(value = "im_chat")
public class ImChatPo extends BasePo {

    /**
     * 会话视图ID
     */
    @TableId(value = "chat_id")
    private Long chatId;

    /**
     * 用户ID
     */
    @TableField(value = "user_id")
    private Long userId;

    /**
     * 会话ID
     */
    @TableField(value = "session_id")
    private Long sessionId;

    /**
     * 是否免打扰（0否/1是）
     */
    @TableField(value = "is_mute")
    private Short isMute;

    /**
     * 是否置顶（0否/1是）
     */
    @TableField(value = "is_top")
    private Short isTop;

    /**
     * 最后消息ID
     */
    @TableField(value = "last_message_id")
    private Long lastMessageId;

    /**
     * 最后消息序列
     */
    @TableField(value = "last_sequence")
    private Long lastSequence;

    /**
     * 已读消息序列
     */
    @TableField(value = "read_sequence")
    private Long readSequence;

    /**
     * 未读消息数
     */
    @TableField(value = "unread_count")
    private Long unreadCount;

    /**
     * 最近聊天时间
     */
    @TableField(value = "last_chat_time")
    private LocalDateTime lastChatTime;

}
