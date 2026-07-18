package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_risk_user_ban")
public class ImRiskUserBanPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Short banType;
    private Short banScope;
    private LocalDateTime banUntil;
    private String reason;
    private Short status;
    private Long operatorId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
