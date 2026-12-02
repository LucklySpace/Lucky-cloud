package com.xy.lucky.push.notify.channel.sms;

/**
 * 短信服务商 SPI：一个实现 = 一家服务商（aliyun / tencent / twilio / vonage / generic-http / console）。
 *
 * <p>服务商只做「把一条短信送达一个 E.164 号码」这一件事；模板渲染/多语言/幂等在编排层，
 * 泳道路由/故障转移/熔断在 {@link SmsRouter}，重试/死信在 {@link SmsDeliveryWorker}，服务商一概不感知。
 * 抛出 {@link SmsProviderException} 即视为本服务商失败，路由器转链上下一家。
 *
 * <p><b>实现须知</b>：{@link #configured()} 为 false 的服务商不参与路由（凭证未配置≠故障），
 * 实现里不必再防御空凭证；网络调用必须设置连接/读取超时；失败信息里不得泄露凭证。
 */
public interface SmsProvider {

    /** 服务商名（小写，作路由配置键与日志/审计标识）。 */
    String name();

    /** 凭证是否配置齐全。false 时被路由器跳过。 */
    boolean configured();

    /**
     * 发送一条短信。
     *
     * @throws SmsProviderException 发送失败（网络/服务商侧拒绝），路由器将转下一家
     */
    void send(SmsMessage message) throws SmsProviderException;
}
