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

    @TableId(value = "chat_id")
    private Long chatId;

    @TableField(value = "owner_id")
    private Long ownerId;

    @TableField(value = "session_id")
    private Long sessionId;

    @TableField(value = "is_mute")
    private Short isMute;

    @TableField(value = "is_top")
    private Short isTop;

    @TableField(value = "last_message_id")
    private Long lastMessageId;

    @TableField(value = "sequence")
    private Long sequence;

    @TableField(value = "read_seq")
    private Long readSeq;

    @TableField(value = "unread_count")
    private Long unreadCount;

    @TableField(value = "last_chat_time")
    private LocalDateTime lastChatTime;

}
