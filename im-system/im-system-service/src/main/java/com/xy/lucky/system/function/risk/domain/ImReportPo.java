package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_report")
public class ImReportPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String requestId;
    private Long reporterId;
    private String targetType;
    private String targetId;
    private String reasonCode;
    private String description;
    private Long caseId;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
