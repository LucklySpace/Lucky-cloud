package com.xy.lucky.auth.sms;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * 短信多渠道配置（前缀 {@code lucky.im.sms}）。
 *
 * <p><b>路由模型</b>：号码按国家码分成两条泳道——{@code domestic}（= default-country-code，默认 86）
 * 与 {@code international}，各自一条渠道链按序故障转移；未配置凭证的渠道自动跳过。
 *
 * <p>凭证一律经 env / Nacos 注入（{@code ${VAR:}}），配合 {@link RefreshScope} 可热更；
 * 另支持 im-system 后台（DB → Redis 快照）运行时覆盖，见 {@link SmsRuntimeConfig}。
 */
@Data
@Component
@RefreshScope
@ConfigurationProperties(prefix = "lucky.im.sms")
public class SmsChannelProperties {

    /** 无 + 前缀的裸号码按此国家码归一化（默认中国大陆 86）。 */
    private String defaultCountryCode = "86";

    /** 渠道 HTTP 超时（对所有内置 HTTP 渠道生效）。 */
    private Duration connectTimeout = Duration.ofSeconds(3);
    private Duration readTimeout = Duration.ofSeconds(5);

    /** 泳道 → 渠道链（按序故障转移，未配置凭证的渠道自动跳过）。 */
    private Routes routes = new Routes();

    private Aliyun aliyun = new Aliyun();
    private Tencent tencent = new Tencent();
    private Twilio twilio = new Twilio();
    private Vonage vonage = new Vonage();
    private Console console = new Console();

    @Data
    public static class Routes {
        /** 国内链：阿里云 / 腾讯云主流双活。 */
        private List<String> domestic = List.of("aliyun", "tencent");
        /** 国际链：Twilio / Vonage 全球主流。 */
        private List<String> international = List.of("twilio", "vonage");
    }

    /** 阿里云短信（dysmsapi，RPC HMAC-SHA1 签名）。 */
    @Data
    public static class Aliyun {
        private String endpoint = "https://dysmsapi.aliyuncs.com";
        private String accessKeyId;
        private String accessKeySecret;
        /** 短信签名（如「Lucky」）。 */
        private String signName;
        /** 验证码模板 code（模板形如「验证码 ${code}，${minutes} 分钟内有效」）。 */
        private String templateCode;
    }

    /** 腾讯云短信（TC3-HMAC-SHA256 签名，API 2021-01-11）。 */
    @Data
    public static class Tencent {
        private String endpoint = "https://sms.tencentcloudapi.com";
        private String secretId;
        private String secretKey;
        private String sdkAppId;
        private String signName;
        /** 模板 ID（模板参数序：[验证码, 有效分钟]）。 */
        private String templateId;
        private String region = "ap-guangzhou";
    }

    /** Twilio（Basic Auth REST）。 */
    @Data
    public static class Twilio {
        private String endpoint = "https://api.twilio.com";
        private String accountSid;
        private String authToken;
        /** 发送方号码（E.164）或 Messaging Service 场景下的 from。 */
        private String from;
        /** 文本模板，占位符 {code} / {minutes}。 */
        private String textTemplate = "[Lucky] Your verification code is {code}, valid for {minutes} minutes.";
    }

    /** Vonage（原 Nexmo，api_key/api_secret REST）。 */
    @Data
    public static class Vonage {
        private String endpoint = "https://rest.nexmo.com";
        private String apiKey;
        private String apiSecret;
        /** 发送方标识（alphanumeric sender id 或号码）。 */
        private String from = "Lucky";
        private String textTemplate = "[Lucky] Your verification code is {code}, valid for {minutes} minutes.";
    }

    /** 控制台渠道（仅日志输出验证码，供 dev/联调无凭证跑通全链路；生产勿入路由）。 */
    @Data
    public static class Console {
        private boolean enabled = false;
    }
}
