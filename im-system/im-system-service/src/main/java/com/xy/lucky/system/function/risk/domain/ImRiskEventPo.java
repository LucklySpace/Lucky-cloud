package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_risk_event")
public class ImRiskEventPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String eventId;
    private String scene;
    private Long userId;
    private String deviceId;
    private String ip;
    private String targetId;
    private String action;
    private String riskLevel;
    private Short score;
    private String reasonCode;
    private String riskTags;
    private String matchedRuleIds;
    private Long decisionMicros;
    private LocalDateTime createTime;
}
