package com.xy.lucky.system.function.security.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("im_user_device")
public class ImUserDevicePo extends BasePo {

    @TableId("device_id")
    private Long deviceId;

    @TableField("user_id")
    private Long userId;

    @TableField("device_type")
    private Short deviceType;

    @TableField("device_name")
    private String deviceName;

    @TableField("os_name")
    private String osName;

    @TableField("os_version")
    private String osVersion;

    @TableField("app_version")
    private String appVersion;

    @TableField("push_token")
    private String pushToken;

    @TableField("last_ip")
    private String lastIp;

    @TableField("last_active_time")
    private LocalDateTime lastActiveTime;

    @TableField("status")
    private Short status;
}
