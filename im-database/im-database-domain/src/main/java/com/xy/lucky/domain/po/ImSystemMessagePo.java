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
@Schema(description = "系统消息")
@TableName(value = "im_system_message")
public class ImSystemMessagePo extends BasePo {

    @TableId(value = "message_id")
    private Long messageId;

    @TableField(value = "to_user_id")
    private Long toId;

    @TableField(value = "message_content_type")
    private Integer messageContentType;

    @TableField(value = "message", typeHandler = JacksonTypeHandler.class)
    private Object message;

    @TableField(value = "message_time")
    private LocalDateTime messageTime;

    @TableField(value = "message_temp_id")
    private String messageTempId;

    @TableField(value = "extra", typeHandler = JacksonTypeHandler.class)
    private Object extra;
}
