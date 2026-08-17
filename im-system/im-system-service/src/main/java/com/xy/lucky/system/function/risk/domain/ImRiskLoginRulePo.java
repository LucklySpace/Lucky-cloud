package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_risk_login_rule")
public class ImRiskLoginRulePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String ruleName;
    private Short ruleType;
    private String dimension;
    private Integer threshold;
    private Integer windowSeconds;
    private Short score;
    private Short actionType;
    private Short status;
    private String description;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
