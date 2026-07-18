package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 滑动验证码 challenge 签发请求。
 */
@Data
@Schema(description = "滑动验证码 challenge 签发请求")
public class SliderCaptchaChallengeQueryDto implements Serializable {

    @NotBlank(message = "{auth.sms.phone.required}")
    @Schema(description = "手机号码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String phone;
}
