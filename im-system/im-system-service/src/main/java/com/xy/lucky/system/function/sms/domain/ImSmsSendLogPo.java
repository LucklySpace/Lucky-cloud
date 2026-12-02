package com.xy.lucky.system.function.sms.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 短信发送记录（业务库 im-core，im-push 通知中心落库，本模块只读查询/统计）。
 *
 * <p>im-system 直连 im-core 库读，故在本模块维护一份扁平 PO（与 im-database-domain 解耦）。
 * 手机号列只有 SHA-256 摘要 + 脱敏串，无明文。
 */
@Data
@TableName("im_sms_send_log")
public class ImSmsSendLogPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String taskId;
    private String phoneHash;
    private String phoneMasked;
    private String countryCode;
    private String scene;
    private String lane;
    private String channel;
    private String status;
    private Integer attempts;
    private String errorCode;
    private String errorMsg;
    private String clientIp;
    private String deviceId;
    private LocalDateTime acceptedAt;
    private LocalDateTime sentAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
