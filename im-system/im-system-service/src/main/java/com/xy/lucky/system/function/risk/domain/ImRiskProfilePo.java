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
@TableName(value = "im_risk_profile", autoResultMap = true)
public class ImRiskProfilePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String subjectType;
    private String subjectKey;
    private Short riskScore;
    @TableField(typeHandler = PgTextArrayTypeHandler.class)
    private List<String> riskTags;
    @TableField(typeHandler = PgJsonStringTypeHandler.class)
    private String featureData;
    private LocalDateTime expireAt;
    private Short status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
