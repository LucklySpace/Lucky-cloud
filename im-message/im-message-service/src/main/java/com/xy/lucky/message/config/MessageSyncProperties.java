package com.xy.lucky.message.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 多端同步存储策略（微信式关档的前置：per-device 同步态，P2 脚手架）。
 * <p>
 * 详见 {@code docs/im-message-消息不存表-客户端存储设计.md} §4.2 / §9-P2。
 * <ul>
 *   <li>{@code per-device.enabled=false}（默认）：现状——离线仅按<b>用户</b>维度存储/补投，行为零变化。</li>
 *   <li>{@code per-device.enabled=true}：<b>双写观察</b>——离线在按用户存储之余，<b>额外</b>按收件用户的
 *       设备槽（{@code MOBILE/DESKTOP/WEB}）扇出到 per-device 同步队列（{@code DeviceSyncStore}）。
 *       现状 per-user 补投链路不变（仍是权威），per-device 仅供观察 + 为后续关档切换铺路。</li>
 * </ul>
 * 翻 {@code archive.enabled=false} 之前，必须先在此模式下验证 per-device 队列/游标（见 {@link MessageArchiveProperties}）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.message.sync")
public class MessageSyncProperties {

    /** per-device 同步态开关（默认关=纯 per-user，零变化）。 */
    private PerDevice perDevice = new PerDevice();

    /** per-device 同步项 TTL（秒），默认 7 天。全设备长期离线过期即丢，与现状离线库尽力而为一致。 */
    private long ttlSeconds = 604800L;

    @Data
    public static class PerDevice {
        private boolean enabled = false;
    }
}
