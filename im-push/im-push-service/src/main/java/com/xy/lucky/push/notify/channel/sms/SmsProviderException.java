package com.xy.lucky.push.notify.channel.sms;

/**
 * 服务商发送失败（消息面向日志/审计，不含凭证）。
 *
 * <p><b>permanent 语义</b>：true 表示「稍后重试同一条渠道链也不会成功」的确定性失败
 * （典型：HTTP 4xx 的参数/模板/凭证类错误、缺厂商模板映射），后台投递不再安排下一轮重试，直接进死信；
 * false（默认）表示网络抖动/超时/5xx/限流等暂时性失败，值得退避后重试。
 * 渠道业务码拒绝（HTTP 200 但业务码非成功）刻意保持 transient——各家业务码里混有限流
 * 等可恢复情形，无法通用判定，重试有界不会失控，宁可多试一轮也不误杀。
 */
public class SmsProviderException extends Exception {

    private final boolean permanent;

    public SmsProviderException(String message) {
        this(message, null, false);
    }

    public SmsProviderException(String message, Throwable cause) {
        this(message, cause, false);
    }

    public SmsProviderException(String message, Throwable cause, boolean permanent) {
        super(message, cause);
        this.permanent = permanent;
    }

    public boolean isPermanent() {
        return permanent;
    }
}
