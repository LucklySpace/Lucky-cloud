package com.xy.lucky.system.function.push.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_push_device")
public class ImPushDevicePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String userId;
    private String deviceId;
    private String platform;
    private String channel;
    private String token;
    private String tokenHash;
    private String appCode;
    private String packageName;
    private String deviceName;
    private String deviceModel;
    private String osVersion;
    private String appVersion;
    private String language;
    private String timezone;
    private Boolean notificationEnabled;
    private Short status;
    private String metadata;
    private LocalDateTime lastRegisterTime;
    private LocalDateTime lastActiveTime;
    private LocalDateTime invalidTime;
    private String invalidReason;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
