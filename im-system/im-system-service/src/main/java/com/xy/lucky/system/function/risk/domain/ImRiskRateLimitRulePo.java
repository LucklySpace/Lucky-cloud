package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_risk_rate_limit_rule")
public class ImRiskRateLimitRulePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String ruleName;
    private String bizScene;
    private Integer threshold;
    private Integer windowSeconds;
    private Short actionType;
    private Short status;
    private String description;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
