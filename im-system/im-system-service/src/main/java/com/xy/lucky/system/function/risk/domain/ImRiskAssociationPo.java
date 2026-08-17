package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_risk_association")
public class ImRiskAssociationPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String sourceType;
    private String sourceKey;
    private String targetType;
    private String targetKey;
    private LocalDateTime firstSeen;
    private LocalDateTime lastSeen;
    private Long eventCount;
}
