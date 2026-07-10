package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.typehandler.PgJsonTypeHandler;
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
@Schema(description = "系统通知")
@TableName(value = "im_system_notice", autoResultMap = true)
public class ImSystemNoticePo extends BasePo {

    @TableId(value = "notice_id")
    private Long noticeId;

    @TableField(value = "notice_type")
    private Short noticeType;

    @TableField(value = "title")
    private String title;

    @TableField(value = "content")
    private String content;

    @TableField(value = "payload", typeHandler = PgJsonTypeHandler.class)
    private Object payload;

    @TableField(value = "priority")
    private Short priority;

    @TableField(value = "notice_status")
    private Short noticeStatus;

    @TableField(value = "publish_time")
    private LocalDateTime publishTime;

    @TableField(value = "expire_time")
    private LocalDateTime expireTime;
}
