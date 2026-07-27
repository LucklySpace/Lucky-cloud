package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录二次验证请求（异地 / 换设备登录挑战的第二步）。
 *
 * <p>{@code ticket} 来自登录响应的 {@code verifyTicket}；{@code code} 为发送到
 * 账号绑定手机的短信验证码（{@code POST /login/verify/sms} 触发发码，仅凭 ticket，
 * 客户端全程接触不到明文手机号）。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "登录二次验证请求")
public class LoginVerifyDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "验证票据不能为空")
    @Schema(description = "登录响应返回的 verifyTicket")
    private String ticket;

    @Schema(description = "短信验证码（verify 时必填；verify/sms 发码时不需要）")
    private String code;
}
