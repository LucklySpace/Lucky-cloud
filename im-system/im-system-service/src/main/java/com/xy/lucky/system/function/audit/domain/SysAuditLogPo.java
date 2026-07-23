package com.xy.lucky.system.function.audit.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
@TableName("sys_audit_log")
public class SysAuditLogPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long adminUserId;
    private String adminUsername;
    private String actionModule;
    private String actionType;
    private String permission;
    private String requestMethod;
    private String requestUri;
    private String clientIp;
    private String userAgent;
    private Integer status;
    private Integer httpStatus;
    private Long costMs;
    private String errorMessage;
    private String traceId;
    private OffsetDateTime createdAt;
    private Integer deleted;
}
