package com.xy.lucky.push.notify.channel.email;

import com.xy.lucky.push.notify.config.ImConfigOverrideReader;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * EMAIL 渠道运行时配置：<b>im-system 后台（im_config 键 {@code notify.email}）覆盖 + yml 兜底</b>的单一取值口径。
 *
 * <p>合并语义（字段级，SMTP 配置是一段扁平字段）：DB JSON 里出现且非空的字段覆盖 yml 同名字段，
 * 其余用 yml（{@link EmailChannelProperties}）。读取/缓存/fail-open 见 {@link ImConfigOverrideReader}。
 * 消费者只调 {@link #resolve()} 拿一份不可变的生效快照，发信过程中不受配置热更撕裂。</p>
 */
@Component
public class EmailRuntimeConfig {

    static final String CONFIG_KEY = "notify.email";

    private final EmailChannelProperties defaults;
    private final ImConfigOverrideReader<DbOverride> reader;

    public EmailRuntimeConfig(EmailChannelProperties defaults, StringRedisTemplate stringRedisTemplate) {
        this.defaults = defaults;
        this.reader = new ImConfigOverrideReader<>(stringRedisTemplate, CONFIG_KEY, DbOverride.class);
    }

    /** DB 覆盖片段：字段与 {@link EmailChannelProperties} 同形，全部可空（null = 用 yml）。 */
    @Data
    static class DbOverride {
        private Boolean enabled;
        private String host;
        private Integer port;
        private Boolean ssl;
        private String username;
        private String password;
        private String from;
    }

    /**
     * 生效 SMTP 配置快照。
     *
     * @param ready 渠道是否可用（enabled 且 host/from 齐全）
     */
    public record Settings(boolean enabled, String host, Integer port, boolean ssl,
                           String username, String password, String from) {
        public boolean ready() {
            return enabled && StringUtils.hasText(host) && StringUtils.hasText(from);
        }
    }

    public Settings resolve() {
        DbOverride o = reader.get();
        if (o == null) {
            return new Settings(defaults.isEnabled(), defaults.getHost(), defaults.getPort(), defaults.isSsl(),
                    defaults.getUsername(), defaults.getPassword(), defaults.getFrom());
        }
        return new Settings(
                o.getEnabled() != null ? o.getEnabled() : defaults.isEnabled(),
                text(o.getHost(), defaults.getHost()),
                o.getPort() != null ? o.getPort() : defaults.getPort(),
                o.getSsl() != null ? o.getSsl() : defaults.isSsl(),
                text(o.getUsername(), defaults.getUsername()),
                text(o.getPassword(), defaults.getPassword()),
                text(o.getFrom(), defaults.getFrom()));
    }

    private static String text(String override, String fallback) {
        return StringUtils.hasText(override) ? override : fallback;
    }
}
