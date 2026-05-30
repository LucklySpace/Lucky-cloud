package com.xy.lucky.auth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 短信验证码配置属性
 *
 * <p>对应配置前缀：{@code sms.code}
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.sms.code")
public class SmsCodeProperties {

    /**
     * 验证码有效期，默认 5 分钟
     */
    private Duration ttl = Duration.ofMinutes(5);

    /**
     * 单个手机号最大重试次数，超出则锁定，默认 3 次
     */
    private int maxRetry = 3;

    /**
     * 发送频率限制配置
     */
    private RateLimit rateLimit = new RateLimit();

    /**
     * 短信发送频率限制策略
     */
    @Data
    public static class RateLimit {

        /** 限流统计窗口，默认 1 分钟 */
        private Duration window = Duration.ofMinutes(1);

        /** 单手机号窗口内最大发送次数，默认 3 次 */
        private int phoneLimit = 3;

        /** 单 IP 窗口内最大发送次数，默认 20 次 */
        private int ipLimit = 20;

        /** 单设备窗口内最大发送次数，默认 10 次 */
        private int deviceLimit = 10;

        /** 触发封禁后的封禁时长，默认 10 分钟 */
        private Duration blockDuration = Duration.ofMinutes(10);
    }
}
