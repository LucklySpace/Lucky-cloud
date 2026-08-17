package com.xy.lucky.auth.sms;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

/**
 * 短信渠道运行时配置：<b>im-system 后台（业务库 im_config 表）覆盖 + yml 兜底</b>的单一取值口径。
 *
 * <p>管理面：业务库 im-core 的 {@code im_config} 表（专门的 IM 运行时配置表，与管理库 sys_config
 * 分离）由 im-system 后台经 im 数据源管理，保存后 {@code ImConfigCacheService} 发布 Redis Hash 快照
 * {@code im:config:all}（field=config_key，value=config_value <b>裸串</b>）。本类读取其中
 * {@code sms.channels} 键——只读快照、不直连库，两库边界不跨。
 *
 * <p><b>合并语义（渠道段整体替换，清晰无歧义）</b>：DB JSON 里出现的段（如 {@code aliyun}、
 * {@code routes}）整段覆盖 yml 同名段；未出现的段用 yml（{@link SmsChannelProperties}）。
 * DB 无该键 / JSON 非法 / Redis 不可用 → 完全回退 yml 并告警（fail-open：配置面故障不影响发送）。
 *
 * <p>本地缓存 30s：短信发送本就低频（上游限流），管理端改配置约半分钟内生效，无需订阅刷新频道。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SmsRuntimeConfig {

    /** 与 im-system ImConfigCacheService 的发布契约一致（业务库 im_config → Redis）。 */
    static final String CONFIG_HASH = RedisKeys.Config.ALL;
    static final String CONFIG_KEY = "sms.channels";
    private static final Duration LOCAL_TTL = Duration.ofSeconds(30);

    private final SmsChannelProperties defaults;
    private final StringRedisTemplate stringRedisTemplate;

    private final ObjectMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private volatile Cached cached = new Cached(null, 0L);

    /** DB 覆盖片段：字段与 {@link SmsChannelProperties} 同形，全部可空（null = 未覆盖，用 yml）。 */
    @Data
    static class DbOverride {
        private String defaultCountryCode;
        private SmsChannelProperties.Routes routes;
        private SmsChannelProperties.Aliyun aliyun;
        private SmsChannelProperties.Tencent tencent;
        private SmsChannelProperties.Twilio twilio;
        private SmsChannelProperties.Vonage vonage;
        private SmsChannelProperties.Console console;
    }

    private record Cached(DbOverride override, long expiresAt) {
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

    public SmsChannelProperties.Console console() {
        DbOverride o = override();
        return o != null && o.getConsole() != null ? o.getConsole() : defaults.getConsole();
    }

    /** 取当前 DB 覆盖（30s 本地缓存；null = DB 未配置该键，纯 yml）。 */
    private DbOverride override() {
        long now = System.currentTimeMillis();
        Cached c = cached;
        if (c.expiresAt() > now) {
            return c.override();
        }
        DbOverride loaded = null;
        try {
            Object payload = stringRedisTemplate.opsForHash().get(CONFIG_HASH, CONFIG_KEY);
            loaded = parse(payload == null ? null : String.valueOf(payload));
        } catch (Exception e) {
            log.warn("读取短信渠道 DB 配置失败，回退 yml 兜底", e);
        }
        cached = new Cached(loaded, now + LOCAL_TTL.toMillis());
        return loaded;
    }

    /** 快照 Hash 的 value 即 im_config.config_value 裸串（渠道 JSON 本身）；'{}' 视为未配置。 */
    private DbOverride parse(String payload) throws Exception {
        if (!StringUtils.hasText(payload) || "{}".equals(payload.trim())) {
            return null;
        }
        return mapper.readValue(payload, DbOverride.class);
    }
}
