package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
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
@Schema(description = "离线消息持久化实体")
@TableName(value = "im_offline_message", autoResultMap = true)
public class ImOfflineMessagePo extends BasePo {

    @TableId(value = "id", type = IdType.NONE)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("message_id")
    private Long messageId;

    @TableField(value = "payload", typeHandler = PgJsonTypeHandler.class)
    private Object payload;

    @TableField("delivery_status")
    private Short deliveryStatus;

    @TableField("lock_token")
    private String lockToken;

    @TableField("locked_until")
    private LocalDateTime lockedUntil;

    @TableField("attempts")
    private Integer attempts;

    @TableField("last_error")
    private String lastError;

    @TableField("created_time")
    private LocalDateTime createdTime;

    @TableField("expire_time")
    private LocalDateTime expireTime;
}
