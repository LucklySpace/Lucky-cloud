package com.xy.lucky.auth.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serializable;

/**
 * 滑动验证码 challenge 签发结果。
 */
@Data
@Builder
@Schema(description = "滑动验证码 challenge")
public class SliderCaptchaChallengeVo implements Serializable {

    @Schema(description = "challenge ID")
    private String challengeId;

    @Schema(description = "一次性校验 token")
    private String token;

    @Schema(description = "过期时间戳，毫秒")
    private Long expireAt;
}
