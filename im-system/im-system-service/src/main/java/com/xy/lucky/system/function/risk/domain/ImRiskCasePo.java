package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_risk_case")
public class ImRiskCasePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String caseNo;
    private String targetType;
    private String targetId;
    private Short priority;
    private String status;
    private Integer reportCount;
    private Long assigneeId;
    private String verdict;
    private String resolution;
    private LocalDateTime resolvedAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
