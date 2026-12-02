package com.xy.lucky.system.function.email.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 邮件发送记录（业务库 im-core，im-push 通知中心落库，本模块只读查询/统计）。
 *
 * <p>im-system 直连 im-core 库读，故在本模块维护一份扁平 PO（与 im-database-domain 解耦）。
 * 邮箱列只有 SHA-256 摘要 + 脱敏串，无明文；正文不落库。
 */
@Data
@TableName("im_email_send_log")
public class ImEmailSendLogPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String taskId;
    private String emailHash;
    private String emailMasked;
    private String templateCode;
    private String scene;
    private String subject;
    private String status;
    private String errorMsg;
    private LocalDateTime sentAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
