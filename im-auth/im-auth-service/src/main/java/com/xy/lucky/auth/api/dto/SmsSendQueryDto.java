package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 发送登录短信验证码请求（GET 查询参数绑定）。
 */
@Data
@Schema(description = "短信验证码发送请求")
public class SmsSendQueryDto implements Serializable {

    @NotBlank(message = "phone 不能为空")
    @Schema(description = "手机号码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String phone;
}
