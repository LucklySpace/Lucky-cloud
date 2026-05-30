package com.xy.lucky.auth.utils;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * HTTP 请求上下文工具类
 *
 * <p>提供从 {@link HttpServletRequest} 中提取客户端真实 IP 和设备 ID 的能力，
 * 适配反向代理、CDN 等多层网络环境。
 */
public final class RequestContextUtil {

    private static final String HEADER_X_FORWARDED_FOR = "X-Forwarded-For";
    private static final String HEADER_X_REAL_IP = "X-Real-IP";
    private static final String HEADER_DEVICE_ID = "X-Device-Id";
    private static final String HEADER_USER_AGENT = "User-Agent";

    private RequestContextUtil() {
    }

    /**
     * 解析客户端真实 IP
     *
     * <p>优先级：{@code X-Forwarded-For} 首个 IP → {@code X-Real-IP} → RemoteAddr
     *
     * @param request HTTP 请求
     * @return 客户端 IP 字符串
     */
    public static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader(HEADER_X_FORWARDED_FOR);
        if (StringUtils.hasText(forwarded)) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader(HEADER_X_REAL_IP);
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * 解析设备 ID
     *
     * <p>优先从请求头 {@code X-Device-Id} 获取；不存在时以 User-Agent + IP 的 SHA-256
     * 摘要作为虚拟设备 ID，保证同一浏览器+IP 组合的稳定标识。
     *
     * @param request  HTTP 请求
     * @param clientIp 已解析的客户端 IP（避免重复提取）
     * @return 设备 ID 字符串（最长 64 个字符）
     */
    public static String resolveDeviceId(HttpServletRequest request, String clientIp) {
        String deviceId = request.getHeader(HEADER_DEVICE_ID);
        if (StringUtils.hasText(deviceId)) {
            return deviceId.trim();
        }
        String ua = request.getHeader(HEADER_USER_AGENT);
        String raw = (StringUtils.hasText(ua) ? ua : "") + "|" + (StringUtils.hasText(clientIp) ? clientIp : "");
        return DigestUtils.sha256Hex(raw);
    }

    /**
     * 获取当前线程绑定的 HTTP 请求（不在 Request 上下文中时返回 null）
     *
     * @return 当前请求，或 null
     */
    public static HttpServletRequest getRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            return sra.getRequest();
        }
        return null;
    }
}
