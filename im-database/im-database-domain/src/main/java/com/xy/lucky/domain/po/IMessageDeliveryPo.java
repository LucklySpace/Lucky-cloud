package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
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
@Schema(description = "消息投递状态记录")
@TableName(value = "im_message_delivery")
public class IMessageDeliveryPo extends BasePo {

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.NONE)
    private Long id;

    /**
     * 消息ID
     */
    @TableField(value = "message_id")
    private Long messageId;

    /**
     * 用户ID
     */
    @TableField(value = "user_id")
    private Long userId;

    /**
     * im-connect实例ID
     */
    @TableField(value = "broker_id")
    private String brokerId;

    /**
     * 状态（0待投递/1已发送/2已送达/3失败）
     */
    @TableField(value = "status")
    private Short status;

    /**
     * 尝试次数
     */
    @TableField(value = "attempts")
    private Integer attempts;

    /**
     * 最后尝试时间
     */
    @TableField(value = "last_attempt_time")
    private LocalDateTime lastAttemptTime;

    /**
     * 投递时间
     */
    @TableField(value = "delivered_time")
    private LocalDateTime deliveredTime;
}
