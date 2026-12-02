package com.xy.lucky.push.notify.channel.email;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 通知中心 EMAIL 渠道配置（SMTP）。前缀 {@code lucky.im.notify.email}。
 *
 * <p>默认关闭；启用需配齐 host/username/password/from。{@code ssl=true} 走 SMTPS（465），
 * 否则走 STARTTLS（587）。凭证不下发客户端，仅服务端持有。</p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "lucky.im.notify.email")
public class EmailChannelProperties {

    private boolean enabled = false;
    private String host;
    private Integer port = 587;
    private String username;
    private String password;
    private String from;
    private boolean ssl = false;
}
