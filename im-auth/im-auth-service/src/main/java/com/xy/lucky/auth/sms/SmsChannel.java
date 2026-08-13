package com.xy.lucky.auth.sms;

/**
 * 短信渠道 SPI：一个实现 = 一家短信服务商。
 *
 * <p>渠道只做「把验证码送达一个 E.164 号码」这一件事；限流、验证码生成/存储、滑块防刷均在上游
 * （{@code SmsServiceImpl} / {@code RateLimitService}），渠道不感知。路由与故障转移见
 * {@link SmsChannelRouter}：渠道抛出 {@link SmsChannelException} 即视为本渠道失败，路由器转下一渠道。
 *
 * <p><b>实现须知</b>：{@link #isConfigured()} 为 false 的渠道不参与路由（凭证未配置≠故障），
 * 因此实现里不必再防御空凭证；网络调用必须设置超时（连接/读取），失败信息里不得泄露凭证。
 */
public interface SmsChannel {

    /** 渠道名（小写，作路由配置键与日志标识）：aliyun / tencent / twilio / vonage / console。 */
    String name();

    /** 凭证是否配置齐全。false 时渠道被路由器跳过。 */
    boolean isConfigured();

    /**
     * 发送验证码短信。
     *
     * @param request 已归一化的发送请求
     * @throws SmsChannelException 发送失败（网络/服务商侧拒绝），路由器将转下一渠道
     */
    void send(SmsRequest request) throws SmsChannelException;

    /**
     * 发送请求（号码已归一化）。
     *
     * @param e164Phone     E.164 格式完整号码（含 +，如 +8613800138000），国际渠道直接可用
     * @param nationalPhone 去掉国家码的本地号码（如 13800138000），国内渠道（阿里云/腾讯云/榛子云）用
     * @param countryCode   国家码（不含 +，如 86 / 1）
     * @param code          验证码明文
     * @param validMinutes  有效期（分钟），供模板占位
     */
    record SmsRequest(String e164Phone, String nationalPhone, String countryCode,
                      String code, long validMinutes) {
    }

    /**
     * 渠道发送失败（消息面向日志，不含凭证）。
     *
     * <p><b>permanent 语义</b>：true 表示「稍后重试同一条渠道链也不会成功」的确定性失败
     * （典型：HTTP 4xx 的参数/模板/凭证类错误），后台投递不再安排下一轮重试，直接进死信；
     * false（默认）表示网络抖动/超时/5xx/限流等暂时性失败，值得退避后重试。
     * 渠道业务码拒绝（HTTP 200 但业务码非成功）刻意保持 transient——各家业务码里混有限流
     * 等可恢复情形，无法通用判定，重试有界不会失控，宁可多试一轮也不误杀。
     */
    class SmsChannelException extends Exception {

        private final boolean permanent;

        public SmsChannelException(String message) {
            this(message, null, false);
        }

        public SmsChannelException(String message, Throwable cause) {
            this(message, cause, false);
        }

        public SmsChannelException(String message, Throwable cause, boolean permanent) {
            super(message, cause);
            this.permanent = permanent;
        }

        public boolean isPermanent() {
            return permanent;
        }
    }
}
