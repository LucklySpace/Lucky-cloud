package com.xy.lucky.system.function.rbac.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
@TableName("sys_login_device")
public class SysLoginDevicePo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String deviceKey;
    private String deviceFingerprint;
    private String deviceType;
    private String osName;
    private String browserName;
    private String clientIp;
    private String userAgent;
    private OffsetDateTime firstLoginAt;
    private OffsetDateTime lastLoginAt;
    private Long loginCount;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer deleted;
}
