package com.xy.lucky.auth.utils;

import com.xy.lucky.risk.domain.IpNetwork;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

/**
 * HTTP 请求上下文工具类
 *
 * <p>提供从 {@link HttpServletRequest} 中提取客户端真实 IP 和设备 ID 的能力，
 * 适配反向代理、CDN 等多层网络环境。
 */
public final class RequestContextUtil {

    private static final String HEADER_DEVICE_ID = "X-Device-Id";
    private static final String HEADER_USER_AGENT = "User-Agent";
    private static final String HEADER_X_REAL_IP = "X-Real-IP";
    private static final String HEADER_X_FORWARDED_FOR = "X-Forwarded-For";
    /** IP 字面量白名单：拒绝主机名，避免 {@link InetAddress#getByName} 触发 DNS 解析。 */
    private static final Pattern IP_LITERAL = Pattern.compile("[0-9A-Fa-f:.]{1,45}");

    /**
     * 可信代理网段（{@code lucky.im.auth.trusted-proxies}），由 {@code TrustedProxyProperties} 启动期装载。
     * 默认空 = 不信任任何转发头，客户端 IP 恒取 TCP 对端。
     */
    private static volatile List<IpNetwork> trustedProxies = List.of();

    private RequestContextUtil() {
    }

    /**
     * 装载可信代理列表（IP 或 CIDR）。非法条目抛 {@link IllegalArgumentException}，由启动期 fail-fast。
     */
    public static void configureTrustedProxies(Collection<String> proxies) {
        if (proxies == null || proxies.isEmpty()) {
            trustedProxies = List.of();
            return;
        }
        trustedProxies = proxies.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .map(RequestContextUtil::parseNetwork)
                .toList();
    }

    private static IpNetwork parseNetwork(String cidr) {
        try {
            return IpNetwork.parse(cidr);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("lucky.im.auth.trusted-proxies 含非法 IP/CIDR: " + cidr, e);
        }
    }

    /**
     * 解析客户端真实 IP
     *
     * <p>{@code remoteAddr} 未命中可信代理（默认无可信代理）→ 直接返回 {@code remoteAddr}，转发头一律忽略
     * （客户端可伪造，否则可绕过 IP 限流/风控）；命中可信代理时依次采信：
     * <ol>
     *   <li>{@code X-Real-IP}（由最近一跳代理覆盖写入；其值本身若仍是可信代理则视为多跳中转，继续看 XFF）；</li>
     *   <li>{@code X-Forwarded-For} 自右向左第一个非可信跳——右侧由可信代理逐跳追加、左侧可被客户端预填伪造，
     *       故不能取最左；整条链全是可信代理时退回 {@code remoteAddr}。</li>
     * </ol>
     *
     * @param request HTTP 请求
     * @return 客户端 IP 字符串
     */
    public static String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        List<IpNetwork> trusted = trustedProxies;
        if (trusted.isEmpty() || !isTrusted(trusted, remoteAddr)) {
            return remoteAddr;
        }
        String realIp = normalizeIpLiteral(request.getHeader(HEADER_X_REAL_IP));
        if (StringUtils.hasText(realIp) && !isTrusted(trusted, realIp)) {
            return realIp;
        }
        String forwardedFor = request.getHeader(HEADER_X_FORWARDED_FOR);
        if (StringUtils.hasText(forwardedFor)) {
            String[] hops = forwardedFor.split(",");
            for (int i = hops.length - 1; i >= 0; i--) {
                String hop = normalizeIpLiteral(hops[i]);
                if (StringUtils.hasText(hop) && !isTrusted(trusted, hop)) {
                    return hop;
                }
            }
        }
        return remoteAddr;
    }

    private static boolean isTrusted(List<IpNetwork> trusted, String ip) {
        if (!StringUtils.hasText(ip)) {
            return false;
        }
        for (IpNetwork network : trusted) {
            if (network.contains(ip)) {
                return true;
            }
        }
        return false;
    }

    /** 归一化 IP 字面量（去空白、拒绝非 IP 文本、IPv6 展开为标准形），非法返回空串。 */
    private static String normalizeIpLiteral(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String candidate = value.trim();
        if (!IP_LITERAL.matcher(candidate).matches()) {
            return "";
        }
        try {
            return InetAddress.getByName(candidate).getHostAddress();
        } catch (UnknownHostException e) {
            return "";
        }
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
