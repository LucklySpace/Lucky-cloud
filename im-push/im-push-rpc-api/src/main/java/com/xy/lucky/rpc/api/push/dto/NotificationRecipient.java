package com.xy.lucky.rpc.api.push.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 通知收件人：一个人可同时带多种地址，编排时按渠道各取所需
 * （PUSH 用 userId 解析设备、SMS 取 phone、EMAIL 取 email、INBOX 用 userId）。
 * 缺该渠道所需地址时，该收件人在该渠道上被跳过（不报错）。
 */
@Schema(description = "通知收件人")
public class NotificationRecipient implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户 ID（PUSH/INBOX 及地址回查用）")
    private String userId;

    @Schema(description = "手机号（SMS 用，E.164 或裸号）")
    private String phone;

    @Schema(description = "邮箱（EMAIL 用）")
    private String email;

    public NotificationRecipient() {
    }

    public NotificationRecipient(String userId, String phone, String email) {
        this.userId = userId;
        this.phone = phone;
        this.email = email;
    }

    public static NotificationRecipient ofUser(String userId) {
        return new NotificationRecipient(userId, null, null);
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
