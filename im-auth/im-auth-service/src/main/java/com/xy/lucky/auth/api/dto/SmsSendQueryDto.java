package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 发送登录短信验证码请求（GET 查询参数绑定）。
 */
@Data
@Schema(description = "短信验证码发送请求")
public class SmsSendQueryDto implements Serializable {

    @NotBlank(message = "{auth.sms.phone.required}")
    @Schema(description = "手机号码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String phone;

    @NotBlank(message = "{auth.slider.challenge.required}")
    @Schema(description = "滑动验证码 challenge ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String captchaChallengeId;

    @NotBlank(message = "{auth.slider.token.required}")
    @Schema(description = "滑动验证码一次性 token", requiredMode = Schema.RequiredMode.REQUIRED)
    private String captchaToken;

    @NotNull(message = "{auth.slider.duration.required}")
    @Min(value = 1, message = "{auth.slider.duration.invalid}")
    @Max(value = 60000, message = "{auth.slider.duration.invalid}")
    @Schema(description = "滑动耗时，毫秒", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long captchaDurationMs;

    @NotNull(message = "{auth.slider.distance.required}")
    @Min(value = 1, message = "{auth.slider.distance.invalid}")
    @Max(value = 2000, message = "{auth.slider.distance.invalid}")
    @Schema(description = "滑动距离，像素", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer captchaDistance;

    @NotBlank(message = "{auth.slider.track.required}")
    @Schema(description = "滑动轨迹采样，格式 x,y,t;x,y,t", requiredMode = Schema.RequiredMode.REQUIRED)
    private String captchaTrack;

    @NotBlank(message = "{auth.slider.signature.required}")
    @Schema(description = "滑动轨迹签名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String captchaSignature;
}
