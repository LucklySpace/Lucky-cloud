package com.xy.lucky.auth.service;

/**
 * 短信验证码：码生成/存储/原子校验在本模块，投递委托 im-push 通知中心（{@code SmsDeliveryGateway}）。
 */
public interface SmsService {

    String generateAndStore(String phone, String clientIp, String deviceId);

    VerifyResult verifyAndConsume(String phone, String plainCode, String deviceId, String clientIp);

    void deleteCode(String phone);

    /**
     * 限流 → 风控 → 生成并存码 → 通知中心受理；未受理时清理验证码并抛出。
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
