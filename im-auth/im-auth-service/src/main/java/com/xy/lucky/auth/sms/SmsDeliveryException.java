package com.xy.lucky.auth.sms;

/**
 * 验证码短信投递未被通知中心受理（RPC 失败 / 未受理）。上游据此删码并转「发送失败」。
 */
public class SmsDeliveryException extends Exception {

    public SmsDeliveryException(String message) {
        super(message);
    }

    public SmsDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
