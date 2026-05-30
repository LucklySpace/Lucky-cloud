package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 二维码生成/状态轮询请求（GET 查询参数绑定）。
 *
 * <p>查询参数名为 {@code qrCode}，与 {@link QrCodeScanDto} 字段语义一致。
 */
@Data
@Schema(description = "二维码查询请求")
public class QrCodeQueryDto implements Serializable {

    @NotBlank(message = "qrCode 不能为空")
    @Schema(description = "二维码唯一标识（客户端生成）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String qrCode;
}
