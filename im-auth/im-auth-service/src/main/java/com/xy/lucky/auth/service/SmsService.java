package com.xy.lucky.auth.service;

/**
 * 短信验证码：网关发送、Redis 存储与原子校验。
 */
public interface SmsService {

    String generateAndStore(String phone, String clientIp, String deviceId);

    VerifyResult verifyAndConsume(String phone, String plainCode, String deviceId, String clientIp);

    void deleteCode(String phone);

    /**
     * 限流 → 生成并落库 → 调用 SMS 网关；网关失败时清理验证码。
     */
    Boolean sendMessage(String phone, String clientIp, String deviceId);

    enum VerifyResult {
        OK,
        NOT_FOUND,
        WRONG_CODE,
        DEVICE_MISMATCH,
        IP_MISMATCH,
        LOCKED
    }
}
