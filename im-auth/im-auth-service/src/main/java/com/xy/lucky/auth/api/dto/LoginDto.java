package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 统一登录请求体
 *
 * <p>支持三种认证方式：
 * <ul>
 *   <li>{@code form}  - 账号密码登录：principal=用户ID，credentials=RSA加密后的密码</li>
 *   <li>{@code sms}   - 手机短信登录：principal=手机号，credentials=RSA加密后的验证码</li>
 *   <li>{@code scan}  - 二维码扫码登录：principal=二维码ID，credentials=临时登录密码</li>
 * </ul>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "统一登录请求")
public class LoginDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "认证主体不能为空")
    @Schema(description = "认证主体：用户名、手机号或二维码ID")
    private String principal;

    @NotBlank(message = "认证凭证不能为空")
    @Schema(description = "认证凭证：RSA加密的密码/验证码，或二维码临时密码")
    private String credentials;

    @NotBlank(message = "认证类型不能为空")
    @Schema(description = "认证类型", example = "form | sms | scan", allowableValues = {"form", "sms", "scan"})
    private String authType;

    // ==================== 登录环境（安全画像，全部可选，老客户端不传即向后兼容） ====================

    @Schema(description = "设备指纹：客户端采集的稳定硬件/环境标识，用于换设备识别；缺省退化为 X-Device-Id")
    private String deviceFingerprint;

    @Schema(description = "设备名称（展示用，如 “Dennis 的 MacBook Pro” / “Xiaomi 14”）")
    private String deviceName;

    @Schema(description = "设备类型", example = "desktop | mobile | web")
    private String deviceType;
}
