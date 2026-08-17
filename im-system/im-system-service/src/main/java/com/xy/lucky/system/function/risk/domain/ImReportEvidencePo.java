package com.xy.lucky.system.function.risk.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.system.framework.common.typehandler.PgJsonStringTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName(value = "im_report_evidence", autoResultMap = true)
public class ImReportEvidencePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long reportId;
    private String evidenceType;
    @TableField(typeHandler = PgJsonStringTypeHandler.class)
    private String snapshot;
    private String contentHash;
    private LocalDateTime createTime;
}
