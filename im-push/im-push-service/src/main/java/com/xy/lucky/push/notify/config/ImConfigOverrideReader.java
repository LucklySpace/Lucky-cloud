package com.xy.lucky.push.notify.config;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

/**
 * im-system 后台「IM 运行时配置」（业务库 im_config → Redis Hash 快照 {@code im:config:all}，
 * field=config_key、value=config_value 裸串）的<b>只读消费端</b>：按键读一段 JSON 覆盖片段。
 *
 * <p>语义：DB 无该键 / 值为空或 {@code {}} / JSON 非法 / Redis 不可用 → 返回 null（= 完全走 yml）并告警，
 * <b>fail-open</b>：配置面故障不影响发送。本地缓存 {@value #LOCAL_TTL_SECONDS}s：通知发送本就低频，
 * 管理端改配置约半分钟内生效，无需订阅刷新频道。SMS / EMAIL 渠道的运行时配置共用本读取器。</p>
 *
 * @param <T> 覆盖片段类型（字段全部可空，null = 未覆盖）
 */
@Slf4j
public final class ImConfigOverrideReader<T> {

    static final String CONFIG_HASH = RedisKeys.Config.ALL;
    static final long LOCAL_TTL_SECONDS = 30;

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final StringRedisTemplate redis;
    private final String configKey;
    private final Class<T> type;
    private final Duration ttl;

    private volatile Cached<T> cached = new Cached<>(null, 0L);

    private record Cached<T>(T value, long expiresAt) {
    }

    public ImConfigOverrideReader(StringRedisTemplate redis, String configKey, Class<T> type) {
        this(redis, configKey, type, Duration.ofSeconds(LOCAL_TTL_SECONDS));
    }

    ImConfigOverrideReader(StringRedisTemplate redis, String configKey, Class<T> type, Duration ttl) {
        this.redis = redis;
        this.configKey = configKey;
        this.type = type;
        this.ttl = ttl;
    }

    /** 当前覆盖片段（30s 本地缓存）；null = 未配置，纯 yml。 */
    public T get() {
        long now = System.currentTimeMillis();
        Cached<T> c = cached;
        if (c.expiresAt() > now) {
            return c.value();
        }
        T loaded = null;
        try {
            Object payload = redis.opsForHash().get(CONFIG_HASH, configKey);
            loaded = parse(payload == null ? null : String.valueOf(payload));
        } catch (Exception e) {
            log.warn("event=notify.config action=load status=fallback-yml key={} err={}", configKey, e.toString());
        }
        cached = new Cached<>(loaded, now + ttl.toMillis());
        return loaded;
    }

    /** 快照 value 即 im_config.config_value 裸串（JSON 本身）；'{}' 视为未配置。 */
    private T parse(String payload) throws Exception {
        if (!StringUtils.hasText(payload) || "{}".equals(payload.trim())) {
            return null;
        }
        return MAPPER.readValue(payload, type);
    }
}
