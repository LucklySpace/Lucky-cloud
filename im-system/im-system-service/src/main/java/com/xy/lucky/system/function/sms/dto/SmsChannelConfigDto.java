package com.xy.lucky.system.function.sms.dto;

import com.xy.lucky.rpc.api.push.dto.SmsChannelStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 短信渠道结构化配置（im_config {@code sms.channels} 的类型化视图；字段与 im-push
 * {@code SmsRuntimeConfig.DbOverride} 同形，JSON 键 camelCase）。
 *
 * <p><b>密钥 write-only</b>：读取回显时密钥字段一律置为 {@link #SECRET_MASK}（有值）或 null（无值），
 * 保存时密钥字段留空/等于掩码 = 沿用已存值，非空 = 覆盖。所有段可空：null 段 = 不覆盖 im-push yml。</p>
 */
public final class SmsChannelConfigDto {

    public static final String SECRET_MASK = "******";

    private SmsChannelConfigDto() {
    }

    /** 落库/回显的配置本体。 */
    @Data
    public static class Config {
        private String defaultCountryCode;
        private Routes routes;
        private Aliyun aliyun;
        private Tencent tencent;
        private Twilio twilio;
        private Vonage vonage;
        private GenericHttp genericHttp;
        private Console console;
    }

    @Data
    public static class Routes {
        private List<String> domestic;
        private List<String> international;
    }

    @Data
    public static class Aliyun {
        private String endpoint;
        private String accessKeyId;
        /** 密钥（write-only）。 */
        private String accessKeySecret;
        private String signName;
        /** 通知模板 code → 阿里云模板 code。 */
        private Map<String, String> templates = new LinkedHashMap<>();
    }

    @Data
    public static class Tencent {
        private String endpoint;
        private String secretId;
        /** 密钥（write-only）。 */
        private String secretKey;
        private String sdkAppId;
        private String signName;
        private String region;
        /** 通知模板 code → {id, params}。 */
        private Map<String, TencentTemplate> templates = new LinkedHashMap<>();
    }

    @Data
    public static class TencentTemplate {
        private String id;
        private List<String> params;
    }

    @Data
    public static class Twilio {
        private String endpoint;
        private String accountSid;
        /** 密钥（write-only）。 */
        private String authToken;
        private String from;
    }

    @Data
    public static class Vonage {
        private String endpoint;
        private String apiKey;
        /** 密钥（write-only）。 */
        private String apiSecret;
        private String from;
    }

    @Data
    public static class GenericHttp {
        private String endpoint;
        /** 密钥（write-only）。 */
        private String apiKey;
        private String phoneField;
        private String textField;
    }

    @Data
    public static class Console {
        private Boolean enabled;
    }

    /** GET 响应：配置（密钥已掩码）+ im-push 实时生效状态（不可用时 statusAvailable=false）。 */
    @Schema(description = "短信渠道配置视图")
    public record View(
            @Schema(description = "im_config 中的结构化配置（密钥掩码）") Config config,
            @Schema(description = "im-push 实时生效状态；im-push 不可达时为 null") SmsChannelStatus status,
            @Schema(description = "实时状态是否可用") boolean statusAvailable,
            @Schema(description = "已注册服务商名（路由链可选项）") List<String> knownProviders
    ) {
    }
}
