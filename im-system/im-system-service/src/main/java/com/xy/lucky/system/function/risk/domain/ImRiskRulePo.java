package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.system.framework.common.typehandler.PgJsonStringTypeHandler;
import com.xy.lucky.system.framework.common.typehandler.PgTextArrayTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "im_risk_rule", autoResultMap = true)
public class ImRiskRulePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String ruleCode;
    private String ruleName;
    private String bizScene;
    @TableField(typeHandler = PgJsonStringTypeHandler.class)
    private String conditions;
    private Short score;
    private String action;
    @TableField(typeHandler = PgTextArrayTypeHandler.class)
    private List<String> riskTags;
    private Integer priority;
    private Long ruleVersion;
    private Short status;
    private String description;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
