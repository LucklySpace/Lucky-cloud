package com.xy.lucky.gateway.utils;


import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;


@Slf4j
public class IPAddressUtil {

    private static final String IP_UTILS_FLAG = ",";
    private static final String UNKNOWN = "unknown";
    private static final String LOCALHOST_IP = "0:0:0:0:0:0:0:1";
    private static final String LOCALHOST_IP1 = "127.0.0.1";

    public static String getIPAddress(ServerHttpRequest request) {
        return getIPAddress(request, List.of());
    }

    /**
     * 获取客户端 IP。默认只使用 TCP 对端；仅当对端位于可信代理精确列表时，才采用由代理覆盖写入的
     * X-Real-IP。不能无条件信任 X-Forwarded-For，否则客户端直连时可伪造 IP 绕过限流。
     */
    public static String getIPAddress(ServerHttpRequest request, Collection<String> trustedProxies) {
        if (request == null || request.getRemoteAddress() == null) {
            return "";
        }
        String peerIp = request.getRemoteAddress().getAddress().getHostAddress();
        if (!isTrustedProxy(peerIp, trustedProxies)) {
            return peerIp;
        }

        String realIp = normalizeIpLiteral(request.getHeaders().getFirst("X-Real-IP"));
        return StringUtils.hasText(realIp) ? realIp : peerIp;
    }

    private static boolean isTrustedProxy(String peerIp, Collection<String> trustedProxies) {
        if (trustedProxies == null || trustedProxies.isEmpty()) {
            return false;
        }
        String normalizedPeer = normalizeIpLiteral(peerIp);
        return trustedProxies.stream()
                .map(IPAddressUtil::normalizeIpLiteral)
                .anyMatch(candidate -> StringUtils.hasText(candidate) && candidate.equals(normalizedPeer));
    }

    private static String normalizeIpLiteral(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String candidate = value.trim();
        if (candidate.length() > 45 || !candidate.matches("[0-9A-Fa-f:.]+")) {
            return "";
        }
        try {
            return InetAddress.getByName(candidate).getHostAddress();
        } catch (UnknownHostException e) {
            return "";
        }
    }

    private static String getHeaderIP(ServerHttpRequest request, String headerName) {
        String ip = Objects.requireNonNullElse(request.getHeaders().getFirst(headerName), "");
        return isValidIP(ip) ? ip : "";
    }

    private static boolean isValidIP(String ip) {
        return StringUtils.hasLength(ip) && !UNKNOWN.equalsIgnoreCase(ip);
    }


    public static InetAddress getLocalHostExactAddress() {
        try {
            InetAddress candidateAddress = null;

            Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();
            while (networkInterfaces.hasMoreElements()) {
                NetworkInterface iface = networkInterfaces.nextElement();
                // 该网卡接口下的ip会有多个，也需要一个个的遍历，找到自己所需要的
                for (Enumeration<InetAddress> inetAddrs = iface.getInetAddresses(); inetAddrs.hasMoreElements(); ) {
                    InetAddress inetAddr = inetAddrs.nextElement();
                    // 排除loopback回环类型地址（不管是IPv4还是IPv6 只要是回环地址都会返回true）
                    if (!inetAddr.isLoopbackAddress()) {
                        if (inetAddr.isSiteLocalAddress()) {
                            // 如果是site-local地址，就是它了 就是我们要找的
                            // ~~~~~~~~~~~~~绝大部分情况下都会在此处返回你的ip地址值~~~~~~~~~~~~~
                            return inetAddr;
                        }

                        // 若不是site-local地址 那就记录下该地址当作候选
                        if (candidateAddress == null) {
                            candidateAddress = inetAddr;
                        }

                    }
                }
            }

            // 如果出去loopback回环地之外无其它地址了，那就回退到原始方案吧
            return candidateAddress == null ? InetAddress.getLocalHost() : candidateAddress;
        } catch (Exception e) {
            log.warn("get local host exact address failed", e);
        }
        return null;
    }
}
