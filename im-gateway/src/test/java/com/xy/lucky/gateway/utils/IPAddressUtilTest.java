package com.xy.lucky.gateway.utils;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;

import java.net.InetSocketAddress;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IPAddressUtilTest {

    @Test
    void usesRealIpOnlyWhenImmediatePeerIsTrusted() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/business/api/v1/chat/list")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 9191))
                .header("X-Real-IP", "192.168.8.15")
                .build();

        assertThat(IPAddressUtil.getIPAddress(request, List.of("127.0.0.1", "::1")))
                .isEqualTo("192.168.8.15");
    }

    @Test
    void ignoresSpoofedForwardedHeaderFromUntrustedPeer() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/business/api/v1/chat/list")
                .remoteAddress(new InetSocketAddress("198.51.100.20", 9191))
                .header("X-Real-IP", "192.168.8.15")
                .build();

        assertThat(IPAddressUtil.getIPAddress(request, List.of("127.0.0.1", "::1")))
                .isEqualTo("198.51.100.20");
    }

    @Test
    void fallsBackToPeerWhenTrustedProxySendsInvalidIp() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/business/api/v1/chat/list")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 9191))
                .header("X-Real-IP", "not-an-ip")
                .build();

        assertThat(IPAddressUtil.getIPAddress(request, List.of("127.0.0.1")))
                .isEqualTo("127.0.0.1");
    }
}
