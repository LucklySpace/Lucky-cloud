package com.xy.lucky.message.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 消息存档策略开关（微信式「消息不存表」的总开关，P0 脚手架）。
 * <p>
 * 详见 {@code docs/im-message-消息不存表-客户端存储设计.md}。
 * <ul>
 *   <li>{@code enabled=true}（默认）：现状——每条消息永久落 {@code im_private_message}/{@code im_group_message}，
 *       发送幂等由消息表的 {@code (from_id, message_temp_id)} 唯一约束承担。行为零变化。</li>
 *   <li>{@code enabled=false}：微信式不存表——正文只在客户端，服务端不写消息表；发送幂等改由 Redis 承担
 *       （见 {@code SendDedupStore}）。
 *       ⚠️ 关档前必须先上线 per-device 同步存储，否则多端补齐会断。</li>
 * </ul>
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.message.archive")
public class MessageArchiveProperties {

    /** 是否永久存档消息正文。true=现状；false=微信式不存表。 */
    private boolean enabled = true;

    /** 关档时 Redis 发送幂等窗口（秒），须 ≥ 客户端最长重发窗口。 */
    private long dedupWindowSeconds = 600;
}
