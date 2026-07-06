package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 二维码扫码授权请求体（移动端确认授权后提交）。
 *
 * <p>替代 {@code Map} 载荷，明确字段语义与校验规则，避免隐式 key 拼写错误。
 */
@Data
@Schema(description = "二维码扫码授权请求")
public class QrCodeScanDto implements Serializable {

    /**
     * 二维码业务 ID（与生成/轮询接口中的标识一致）。
     */
    @NotBlank(message = "qrCode 不能为空")
    @Schema(description = "二维码 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String qrCode;

    /**
     * 授权用户 ID（移动端当前登录用户）。
     */
    @NotNull(message = "userId 不能为空")
    @Schema(description = "授权用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;
}
