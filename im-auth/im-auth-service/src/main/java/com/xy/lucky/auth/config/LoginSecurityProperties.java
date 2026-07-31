package com.xy.lucky.auth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 登录安全（异地登录 / 换设备登录二次验证）配置。
 *
 * <p>仅对 {@code form}（账号密码）登录生效：sms 登录本身就是手机验证（再验证一次无意义），
 * scan 扫码登录由已登录的移动端确认（信任链已建立）。触发验证的前提是账号绑定了手机号，
 * 未绑定时降级为「只记录 + 告警日志」，不阻断登录（可用性优先，避免把用户锁在门外）。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "lucky.im.auth.login-security")
public class LoginSecurityProperties {

    /** 总开关。关闭后完全不评估、不记录，登录行为与改造前一致。 */
    private boolean enabled = true;

    /** 换设备验证：登录设备（指纹/设备ID）不在该用户已知设备集时要求短信二次验证。 */
    private boolean verifyNewDevice = false;

    /** 异地验证：登录 IP 归属省份从未在该用户历史出现时要求短信二次验证。 */
    private boolean verifyNewRegion = false;

    /** 验证票据有效期（秒）。过期须重新走登录。 */
    private long ticketTtlSeconds = 300;

    /** 登录画像（已知设备/常用地）保留天数；到期未活跃自动遗忘。 */
    private long profileTtlDays = 90;

    /** 每用户已知设备上限，超出按最久未用淘汰（防画像键无限膨胀）。 */
    private int maxKnownDevices = 10;
}
