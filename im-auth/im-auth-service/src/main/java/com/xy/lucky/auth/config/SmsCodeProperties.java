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
     * 发送受理与异步投递配置
     */
    private Send send = new Send();

    /**
     * 滑动验证码配置
     */
    private SliderCaptcha sliderCaptcha = new SliderCaptcha();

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

        /** 同号重发最小间隔（服务端强制，前端倒计时之外的护栏），默认 60 秒 */
        private Duration resendInterval = Duration.ofSeconds(60);

        /** 单手机号日发送上限（短信成本护栏），默认 10 条/天 */
        private int phoneDailyLimit = 10;

        /**
         * 全局日发送总量上限（短信成本「事故止血」阀，超出则暂停所有发送）。
         * 默认 0 = 不启用；生产按预算/QPS 估算设定（如 100000）。
         * 这是遭遇短信轰炸时防止账单失控的最后一道闸，独立于单号/IP/设备维度。
         */
        private int globalDailyLimit = 0;
    }

    /**
     * 发送受理与异步投递策略：主链路只受理（限流 + 入队），
     * 真正调渠道由后台投递线程完成，供应商抖动不拖累登录入口。
     */
    @Data
    public static class Send {

        /** 单任务最大投递轮数（每轮 = 整条渠道链 failover 一遍），默认 3 轮 */
        private int maxAttempts = 3;

        /** 投递轮间退避基数（指数递增：1x、2x、4x…），默认 5 秒 */
        private Duration retryBackoff = Duration.ofSeconds(5);

        /** 后台并发发送上限（保护渠道配额），默认 32 */
        private int concurrency = 32;

        /** 渠道连续失败多少次进入熔断，默认 5 次 */
        private int breakerFailureThreshold = 5;

        /** 熔断打开时长（到期后半开放行一次探测），默认 60 秒 */
        private Duration breakerOpenDuration = Duration.ofSeconds(60);
    }

    /**
     * 短信发送前置滑动验证码策略
     */
    @Data
    public static class SliderCaptcha {

        /** 是否启用滑动验证码校验，默认启用 */
        private boolean enabled = true;

        /** challenge 有效期，默认 2 分钟 */
        private Duration ttl = Duration.ofMinutes(2);

        /** 最短滑动耗时，默认 300ms */
        private long minDurationMs = 300;

        /** 最长滑动耗时，默认 15s */
        private long maxDurationMs = 15_000;

        /** 最小采样点数 */
        private int minTrackPoints = 4;

        /** 最小滑动距离，避免极短距离绕过 */
        private int minDistance = 120;

        /** 最大滑动距离，避免异常参数膨胀 */
        private int maxDistance = 1_000;

        /** 轨迹最终距离与上报距离允许误差 */
        private int distanceTolerance = 6;

        /** 轨迹参数最大长度 */
        private int maxTrackPayloadLength = 1_500;
    }
}
