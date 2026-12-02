package com.xy.lucky.auth.utils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 可信代理 XFF 解析：默认不信任任何转发头；仅 remoteAddr 命中可信网段才依次采信 X-Real-IP / X-Forwarded-For。
 */
class RequestContextUtilTest {

    private static final List<String> PRIVATE_NETS = List.of("127.0.0.1/8", "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16");

    @AfterEach
    void reset() {
        RequestContextUtil.configureTrustedProxies(List.of());
    }

    private static MockHttpServletRequest request(String remoteAddr) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr(remoteAddr);
        return req;
    }

    /** 未配置可信代理（默认）：即使带转发头也恒取 remoteAddr。 */
    @Test
    void noTrustedProxies_alwaysRemoteAddr() {
        MockHttpServletRequest req = request("10.0.0.9");
        req.addHeader("X-Forwarded-For", "203.0.113.5");
        req.addHeader("X-Real-IP", "203.0.113.6");
        assertThat(RequestContextUtil.resolveClientIp(req)).isEqualTo("10.0.0.9");
    }

    /** 可信代理 + XFF 链：自右向左取首个非可信跳（客户端可在最左预填伪造 IP，不能取最左）。 */
    @Test
    void trustedProxy_forwardedForPicksFirstUntrustedHopFromRight() {
        RequestContextUtil.configureTrustedProxies(PRIVATE_NETS);
        MockHttpServletRequest req = request("10.0.0.9");
        req.addHeader("X-Forwarded-For", "1.1.1.1, 203.0.113.5, 10.0.0.2, 192.168.1.3");
        assertThat(RequestContextUtil.resolveClientIp(req)).isEqualTo("203.0.113.5");
    }

    /** 可信代理 + X-Real-IP：优先于 XFF。 */
    @Test
    void trustedProxy_prefersRealIp() {
        RequestContextUtil.configureTrustedProxies(PRIVATE_NETS);
        MockHttpServletRequest req = request("192.168.10.1");
        req.addHeader("X-Real-IP", " 198.51.100.7 ");
        req.addHeader("X-Forwarded-For", "203.0.113.5");
        assertThat(RequestContextUtil.resolveClientIp(req)).isEqualTo("198.51.100.7");
    }

    /** 伪造头但 remoteAddr 不可信（公网直连）：忽略转发头。 */
    @Test
    void untrustedPeer_ignoresForgedHeaders() {
        RequestContextUtil.configureTrustedProxies(PRIVATE_NETS);
        MockHttpServletRequest req = request("203.0.113.9");
        req.addHeader("X-Forwarded-For", "10.0.0.1");
        req.addHeader("X-Real-IP", "1.2.3.4");
        assertThat(RequestContextUtil.resolveClientIp(req)).isEqualTo("203.0.113.9");
    }

    /** 转发头非法（主机名/垃圾）或整条链全是可信代理：退回 remoteAddr。 */
    @Test
    void trustedProxy_invalidOrAllTrustedHeadersFallBackToRemoteAddr() {
        RequestContextUtil.configureTrustedProxies(PRIVATE_NETS);
        MockHttpServletRequest req = request("10.0.0.9");
        req.addHeader("X-Real-IP", "evil.example.com");
        req.addHeader("X-Forwarded-For", "10.0.0.2, 172.16.5.5");
        assertThat(RequestContextUtil.resolveClientIp(req)).isEqualTo("10.0.0.9");
    }

    /** 非法 CIDR 配置启动期 fail-fast。 */
    @Test
    void invalidCidrFailsFast() {
        assertThatThrownBy(() -> RequestContextUtil.configureTrustedProxies(List.of("10.0.0.0/99")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("trusted-proxies");
    }
}
