package com.xy.lucky.auth.service;

import com.xy.lucky.auth.api.vo.SliderCaptchaChallengeVo;

/**
 * 短信发送前置滑动验证码 challenge 服务。
 */
public interface SliderCaptchaService {

    /**
     * 签发一个短 TTL、一次性、绑定手机号/IP/设备的 challenge。
     *
     * @param phone    手机号
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @return challenge ID、一次性 token 和过期时间
     */
    SliderCaptchaChallengeVo issue(String phone, String clientIp, String deviceId);

    /**
     * 原子消费 challenge。
     *
     * @param challengeId challenge ID
     * @param token       一次性 token
     * @param phone       手机号
     * @param clientIp    客户端 IP
     * @param deviceId    设备 ID
     */
    void verifyAndConsume(
            String challengeId,
            String token,
            String phone,
            String clientIp,
            String deviceId,
            long durationMs,
            int distance,
            String track,
            String signature);
}
