package com.xy.lucky.lbs.map;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

/**
 * 地图供应商运行时配置:<b>im-system 后台(业务库 im_config 表)覆盖 + yml 兜底</b>。
 *
 * <p>消费 Redis 快照 {@code im:config:all} 的 {@code lbs.map} 键(value 为裸 JSON,契约同短信的
 * {@code sms.channels},由 ImConfigCacheService 发布)。DB JSON 出现的段整段覆盖 yml;
 * '{}' / 缺失 / Redis 不可用 → 全走 yml(fail-open)。本地缓存 30s。
 *
 * <p>yml 前缀 {@code lucky.im.lbs.map}:
 * <pre>
 * lucky.im.lbs.map:
 *   provider: amap            # 首选供应商;未配置 key 时自动降级 osm
 *   amap.key: ${LBS_AMAP_KEY:}
 *   osm.endpoint: https://nominatim.openstreetmap.org
 * </pre>
 */
@Component
public class MapRuntimeConfig {

    static final String CONFIG_HASH = RedisKeys.Config.ALL;
    static final String CONFIG_KEY = "lbs.map";
    private static final Duration LOCAL_TTL = Duration.ofSeconds(30);

    private final Props defaults;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private volatile Cached cached = new Cached(null, 0L);

    public MapRuntimeConfig(Props defaults, StringRedisTemplate stringRedisTemplate) {
        this.defaults = defaults;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** yml 兜底配置(@ConfigurationProperties 绑定)。 */
    @Data
    @Component
    @ConfigurationProperties(prefix = "lucky.im.lbs.map")
    public static class Props {
        /** 首选供应商:amap / osm。 */
        private String provider = "amap";
        private Amap amap = new Amap();
        private Osm osm = new Osm();

        @Data
        public static class Amap {
            private String endpoint = "https://restapi.amap.com";
            private String key;
        }

        @Data
        public static class Osm {
            /** Nominatim 端点(自建实例可替换,遵守公共实例使用政策)。 */
            private String endpoint = "https://nominatim.openstreetmap.org";
            /** Nominatim 政策要求的 User-Agent 标识。 */
            private String userAgent = "lucky-im-lbs/1.0";
        }
    }

    /** DB 覆盖片段(与 Props 同形,可空=未覆盖)。 */
    @Data
    static class DbOverride {
        private String provider;
        private Props.Amap amap;
        private Props.Osm osm;
    }

    private record Cached(DbOverride override, long expiresAt) {
    }

    public String provider() {
        DbOverride o = override();
        return o != null && StringUtils.hasText(o.getProvider()) ? o.getProvider() : defaults.getProvider();
    }

    public Props.Amap amap() {
        DbOverride o = override();
        return o != null && o.getAmap() != null ? o.getAmap() : defaults.getAmap();
    }

    public Props.Osm osm() {
        DbOverride o = override();
        return o != null && o.getOsm() != null ? o.getOsm() : defaults.getOsm();
    }

    private DbOverride override() {
        long now = System.currentTimeMillis();
        Cached c = cached;
        if (c.expiresAt() > now) {
            return c.override();
        }
        DbOverride loaded = null;
        try {
            Object payload = stringRedisTemplate.opsForHash().get(CONFIG_HASH, CONFIG_KEY);
            String json = payload == null ? null : String.valueOf(payload);
            if (StringUtils.hasText(json) && !"{}".equals(json.trim())) {
                loaded = mapper.readValue(json, DbOverride.class);
            }
        } catch (Exception e) {
            // fail-open:配置面故障不影响地图能力,回退 yml
        }
        cached = new Cached(loaded, now + LOCAL_TTL.toMillis());
        return loaded;
    }
}
