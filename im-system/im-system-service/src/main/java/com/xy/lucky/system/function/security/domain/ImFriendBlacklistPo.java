package com.xy.lucky.system.function.security.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("im_friend_blacklist")
public class ImFriendBlacklistPo extends BasePo {

    @TableId("id")
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("target_id")
    private Long targetId;

    @TableField("black_reason")
    private String blackReason;

    @TableField("black_source")
    private Short blackSource;

    @TableField("black_until")
    private LocalDateTime blackUntil;
}
