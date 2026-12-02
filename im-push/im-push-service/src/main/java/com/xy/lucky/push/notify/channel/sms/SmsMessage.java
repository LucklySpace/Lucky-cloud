package com.xy.lucky.push.notify.channel.sms;

import java.util.Map;

/**
 * 交给服务商的短信（号码已归一化、内容已渲染）。
 *
 * <p>两类服务商各取所需：文本类（Twilio/Vonage/通用 HTTP/console）直接发 {@code text}；
 * 厂商模板类（阿里云/腾讯云——国内运营商要求签名+模板报备，正文不可自由发）用
 * {@code templateCode} 映射为厂商模板 ID，再把 {@code variables} 填成厂商模板参数。</p>
 *
 * @param e164Phone     E.164 完整号码（含 +，如 +8613800138000）
 * @param nationalPhone 去国家码的本地号（如 13800138000），国内渠道用
 * @param countryCode   国家码（不含 +，如 86；非本国泳道时可为空）
 * @param templateCode  通知模板 code（如 verify.code），厂商模板映射键
 * @param text          渲染后的短信正文
 * @param variables     模板变量（占位符 → 值），厂商模板参数来源
 */
public record SmsMessage(String e164Phone,
                         String nationalPhone,
                         String countryCode,
                         String templateCode,
                         String text,
                         Map<String, String> variables) {

    public SmsMessage {
        variables = variables == null ? Map.of() : variables;
    }
}
