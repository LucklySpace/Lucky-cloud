package com.xy.lucky.push.notify.channel.sms;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通知中心 SMS 渠道配置（前缀 {@code lucky.im.notify.sms}）——<b>全仓短信凭证唯一配置处</b>。
 *
 * <p><b>路由模型</b>：号码按国家码分成两条泳道——{@code domestic}（= default-country-code，默认 86）
 * 与 {@code international}，各自一条服务商链按序故障转移；未配置凭证的服务商自动跳过。
 *
 * <p><b>厂商模板</b>：国内运营商要求签名+模板报备，阿里云/腾讯云不能自由发文本，故按通知模板 code
 * （如 {@code verify.code}）映射到厂商模板 ID（{@link Aliyun#getTemplates()} / {@link Tencent#getTemplates()}）；
 * yml 里 map 键含点须写成 {@code "[verify.code]"}。国际渠道直接发渲染后的正文。
 *
 * <p>凭证一律经 env / Nacos 注入（{@code ${VAR:}}），Nacos 变更后由 ConfigurationPropertiesRebinder 自动重绑；
 * 另支持 im-system 后台（im_config {@code sms.channels} → Redis 快照）运行时覆盖，见 {@link SmsRuntimeConfig}。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.notify.sms")
public class SmsChannelProperties {

    /** 渠道总开关。关闭时通知中心跳过 SMS 渠道。 */
    private boolean enabled = false;

    /** 无 + 前缀的裸号码按此国家码归一化（默认中国大陆 86）。 */
    private String defaultCountryCode = "86";

    /** 服务商 HTTP 超时（对所有内置 HTTP 服务商生效）。 */
    private Duration connectTimeout = Duration.ofSeconds(3);
    private Duration readTimeout = Duration.ofSeconds(5);

    /** 泳道 → 服务商链（按序故障转移，未配置凭证的自动跳过）。 */
    private Routes routes = new Routes();

    private Aliyun aliyun = new Aliyun();
    private Tencent tencent = new Tencent();
    private Twilio twilio = new Twilio();
    private Vonage vonage = new Vonage();
    private GenericHttp genericHttp = new GenericHttp();
    private Console console = new Console();

    /** 受理/投递分离的 outbox 与后台投递策略。 */
    private Outbox outbox = new Outbox();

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
        /** 通知模板 code → 阿里云模板 code（模板形如「验证码 ${code}，${minutes} 分钟内有效」，参数按名取变量）。 */
        private Map<String, String> templates = new LinkedHashMap<>();
    }

    /** 腾讯云短信（TC3-HMAC-SHA256 签名，API 2021-01-11）。 */
    @Data
    public static class Tencent {
        private String endpoint = "https://sms.tencentcloudapi.com";
        private String secretId;
        private String secretKey;
        private String sdkAppId;
        private String signName;
        private String region = "ap-guangzhou";
        /** 通知模板 code → 腾讯云模板（ID + 参数序：腾讯模板参数按位置 {1}{2}…，须给出变量名顺序）。 */
        private Map<String, Template> templates = new LinkedHashMap<>();

        @Data
        public static class Template {
            private String id;
            /** 模板参数按位置对应的变量名，如 [code, minutes]。 */
            private List<String> params = List.of();
        }
    }

    /** Twilio（Basic Auth REST，直接发渲染正文）。 */
    @Data
    public static class Twilio {
        private String endpoint = "https://api.twilio.com";
        private String accountSid;
        private String authToken;
        /** 发送方号码（E.164）或 Messaging Service 场景下的 from。 */
        private String from;
    }

    /** Vonage（原 Nexmo，api_key/api_secret REST，直接发渲染正文）。 */
    @Data
    public static class Vonage {
        private String endpoint = "https://rest.nexmo.com";
        private String apiKey;
        private String apiSecret;
        /** 发送方标识（alphanumeric sender id 或号码）。 */
        private String from = "Lucky";
    }

    /** 通用 HTTP 网关（自建/三方「一个地址 + 一把 key」形态，表单 POST 正文）。 */
    @Data
    public static class GenericHttp {
        private String endpoint;
        private String apiKey;
        /** 表单里手机号 / 正文字段名。 */
        private String phoneField = "phone";
        private String textField = "text";
    }

    /** 控制台服务商（仅日志输出，供 dev/联调无凭证跑通全链路；生产勿开）。 */
    @Data
    public static class Console {
        private boolean enabled = false;
    }

    /** outbox：主链路只受理入队，发送由后台投递完成，供应商 RT 抖动不进调用方（登录）入口。 */
    @Data
    public static class Outbox {
        /** 任务载荷（手机号/正文/变量）是否 AES-GCM 加密后入 Redis。 */
        private boolean cryptoEnabled = true;
        /** 载荷加密密钥（空缺省：渠道启用且加密开启时必须注入，否则启动失败）。 */
        private String cryptoKey;
        /** 单任务最大投递轮数（每轮 = 整条服务商链 failover 一遍）。 */
        private int maxAttempts = 3;
        /** 投递轮间退避基数（指数递增：1x、2x、4x…）。 */
        private Duration retryBackoff = Duration.ofSeconds(5);
        /** 后台并发发送上限（保护服务商配额）。 */
        private int concurrency = 32;
        /** 命令未指定 expireSeconds 时的默认投递时效：超过仍未投出即弃投。 */
        private Duration defaultMaxAge = Duration.ofMinutes(10);
    }
}
