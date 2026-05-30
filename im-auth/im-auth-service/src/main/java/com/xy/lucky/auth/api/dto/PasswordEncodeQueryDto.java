package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 密码 RSA 加密调试请求（GET 查询参数绑定）。
 */
@Data
@Schema(description = "密码加密调试请求")
public class PasswordEncodeQueryDto implements Serializable {

    @NotBlank(message = "password 不能为空")
    @Schema(description = "密码明文", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;
}
