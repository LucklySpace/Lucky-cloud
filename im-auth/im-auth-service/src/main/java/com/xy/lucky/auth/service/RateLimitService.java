package com.xy.lucky.auth.service;

import java.time.Duration;

/**
 * 接口访问频率限制服务
 *
 * <p>基于 Redis 计数器实现滑动窗口限流，支持按手机号、IP、设备多维度联合限制。
 * 超出阈值后触发临时封禁，抛出 {@code TOO_MANY_REQUESTS} 异常。
 */
public interface RateLimitService {

    /**
     * 两个独立计数器共用同一时间窗口（首次递增时挂载 TTL）。
     *
     * <p>任一计数器超出 {@code maxAttempts}（即递增后的值大于该阈值）则抛出频率限制异常。
     */
    void enforceDualKeyFixedWindow(String keyA, String keyB, int maxAttempts, Duration window);

    /**
     * 校验短信发送是否被允许
     *
     * <p>对手机号、IP、设备 ID 三个维度分别计数，任一维度超出配置阈值则封禁并抛出异常。
     *
     * @param phone    目标手机号
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @return {@code true} 表示当前请求在限制之内
     * @throws com.xy.lucky.security.exception.AuthenticationFailException 超出频率限制时抛出
     */
    boolean allowSmsSend(String phone, String clientIp, String deviceId);
}
