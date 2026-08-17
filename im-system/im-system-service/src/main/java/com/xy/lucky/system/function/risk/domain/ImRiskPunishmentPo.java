package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.system.framework.common.typehandler.PgJsonStringTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName(value = "im_risk_punishment", autoResultMap = true)
public class ImRiskPunishmentPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String punishmentType;
    private String action;
    private LocalDateTime startTime;
    private LocalDateTime expireTime;
    private String reason;
    private Long ruleId;
    private Long caseId;
    private Long operatorId;
    @TableField(typeHandler = PgJsonStringTypeHandler.class)
    private String evidence;
    private String appealStatus;
    private Short status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
