package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_risk_ip_rule")
public class ImRiskIpRulePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String ipValue;
    private Short ipType;
    private Short actionType;
    private LocalDateTime expireAt;
    private String reason;
    private Short status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
