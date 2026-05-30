package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "消息（单聊/群聊统一存储）")
@TableName(value = "im_message")
public class ImMessagePo extends BasePo {

    @TableId(value = "message_id")
    private Long messageId;

    @TableField(value = "session_id")
    private Long sessionId;

    @TableField(value = "from_user_id")
    private Long fromUserId;

    @TableField(value = "message_type")
    private Short messageType;

    @TableField(value = "message_body", typeHandler = JacksonTypeHandler.class)
    private Object messageBody;

    @TableField(value = "message_time")
    private LocalDateTime messageTime;

    @TableField(value = "sequence")
    private Long sequence;

    @TableField(value = "client_message_id")
    private String clientMessageId;

    @TableField(value = "reply_to_message_id")
    private Long replyToMessageId;

    @TableField(value = "ext", typeHandler = JacksonTypeHandler.class)
    private Object ext;
}

