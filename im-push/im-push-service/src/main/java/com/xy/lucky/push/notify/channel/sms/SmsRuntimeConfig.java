package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.push.notify.config.ImConfigOverrideReader;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;

/**
 * 短信服务商运行时配置：<b>im-system 后台（业务库 im_config 表）覆盖 + yml 兜底</b>的单一取值口径。
 *
 * <p>管理面：业务库 im-core 的 {@code im_config} 表由 im-system 后台管理，保存后 {@code ImConfigCacheService}
 * 发布 Redis Hash 快照 {@code im:config:all}（field=config_key，value=config_value <b>裸串</b>）。
 * 本类读取其中 {@code sms.channels} 键——只读快照、不直连库。
 *
 * <p><b>合并语义（段整体替换，清晰无歧义）</b>：DB JSON 里出现的段（如 {@code aliyun}、{@code routes}）
 * 整段覆盖 yml 同名段；未出现的段用 yml（{@link SmsChannelProperties}）。
 * DB 无该键 / JSON 非法 / Redis 不可用 → 完全回退 yml 并告警（fail-open：配置面故障不影响发送）。
 *
 * <p>读取/缓存机制见 {@link ImConfigOverrideReader}（30s 本地缓存、fail-open）。
 */
@Component
public class SmsRuntimeConfig {

    /** 与 im-system ImConfigCacheService 的发布契约一致（业务库 im_config → Redis）。 */
    static final String CONFIG_KEY = "sms.channels";

    private final SmsChannelProperties defaults;
    private final ImConfigOverrideReader<DbOverride> reader;

    public SmsRuntimeConfig(SmsChannelProperties defaults, StringRedisTemplate stringRedisTemplate) {
        this.defaults = defaults;
        this.reader = new ImConfigOverrideReader<>(stringRedisTemplate, CONFIG_KEY, DbOverride.class);
    }

    /** DB 覆盖片段：字段与 {@link SmsChannelProperties} 同形，全部可空（null = 未覆盖，用 yml）。 */
    @Data
    static class DbOverride {
        private String defaultCountryCode;
        private SmsChannelProperties.Routes routes;
        private SmsChannelProperties.Aliyun aliyun;
        private SmsChannelProperties.Tencent tencent;
        private SmsChannelProperties.Twilio twilio;
        private SmsChannelProperties.Vonage vonage;
        private SmsChannelProperties.GenericHttp genericHttp;
        private SmsChannelProperties.Console console;
    }

    public String defaultCountryCode() {
        DbOverride o = override();
        return o != null && StringUtils.hasText(o.getDefaultCountryCode())
                ? o.getDefaultCountryCode() : defaults.getDefaultCountryCode();
    }

    public List<String> domesticRoute() {
        DbOverride o = override();
        return o != null && o.getRoutes() != null ? o.getRoutes().getDomestic() : defaults.getRoutes().getDomestic();
    }

    public List<String> internationalRoute() {
        DbOverride o = override();
        return o != null && o.getRoutes() != null
                ? o.getRoutes().getInternational() : defaults.getRoutes().getInternational();
    }

    public Duration connectTimeout() {
        return defaults.getConnectTimeout();
    }

    public Duration readTimeout() {
        return defaults.getReadTimeout();
    }

    public SmsChannelProperties.Aliyun aliyun() {
        DbOverride o = override();
        return o != null && o.getAliyun() != null ? o.getAliyun() : defaults.getAliyun();
    }

    public SmsChannelProperties.Tencent tencent() {
        DbOverride o = override();
        return o != null && o.getTencent() != null ? o.getTencent() : defaults.getTencent();
    }

    public SmsChannelProperties.Twilio twilio() {
        DbOverride o = override();
        return o != null && o.getTwilio() != null ? o.getTwilio() : defaults.getTwilio();
    }

    public SmsChannelProperties.Vonage vonage() {
        DbOverride o = override();
        return o != null && o.getVonage() != null ? o.getVonage() : defaults.getVonage();
    }

    public SmsChannelProperties.GenericHttp genericHttp() {
        DbOverride o = override();
        return o != null && o.getGenericHttp() != null ? o.getGenericHttp() : defaults.getGenericHttp();
    }

    public SmsChannelProperties.Console console() {
        DbOverride o = override();
        return o != null && o.getConsole() != null ? o.getConsole() : defaults.getConsole();
    }

    /** 取当前 DB 覆盖；null = DB 未配置该键，纯 yml。 */
    private DbOverride override() {
        return reader.get();
    }
}
