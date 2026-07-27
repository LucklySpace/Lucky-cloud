package com.xy.lucky.gateway.gray;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 灰度命中判定:显式头 / 白名单 / 比例 / 匿名默认稳定 + 命中后是否注入下游 X-Gray-Tag。
 */
class GrayGlobalFilterTest {

    private static final String USER_ID = "1001";

    private GrayProperties props(int percentage, List<String> whitelist) {
        GrayProperties p = new GrayProperties();
        p.setEnabled(true);
        p.setVersion("gray");
        p.setPercentage(percentage);
        p.setUidWhitelist(whitelist);
        return p;
    }

    private ServerWebExchange run(GrayProperties props, MockServerHttpRequest request, String userIdAttr) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        if (userIdAttr != null) {
            exchange.getAttributes().put("userId", userIdAttr);
        }
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        when(chain.filter(any())).thenReturn(Mono.empty());
        new GrayGlobalFilter(props).filter(exchange, chain).block();
        org.mockito.Mockito.verify(chain).filter(captor.capture());
        return captor.getValue();
    }

    private String tagOf(ServerWebExchange exchange) {
        return exchange.getRequest().getHeaders().getFirst("X-Gray-Tag");
    }

    @Test
    void disabledPassesThroughWithoutTag() {
        GrayProperties p = props(100, List.of());
        p.setEnabled(false);
        ServerWebExchange out = run(p, MockServerHttpRequest.get("/message/x").build(), USER_ID);
        assertThat(tagOf(out)).isNull();
    }

    @Test
    void explicitHeaderTrueHitsGray() {
        ServerWebExchange out = run(props(0, List.of()),
                MockServerHttpRequest.get("/message/x").header("X-Gray", "true").build(), null);
        assertThat(tagOf(out)).isEqualTo("gray");
    }

    @Test
    void explicitHeaderFalseStaysStable() {
        ServerWebExchange out = run(props(0, List.of()),
                MockServerHttpRequest.get("/message/x").header("X-Gray", "false").build(), USER_ID);
        assertThat(tagOf(out)).isNull();
    }

    @Test
    void explicitHeaderCustomLaneUsesHeaderValue() {
        ServerWebExchange out = run(props(0, List.of()),
                MockServerHttpRequest.get("/message/x").header("X-Gray", "v2").build(), null);
        assertThat(tagOf(out)).isEqualTo("v2");
    }

    @Test
    void whitelistUidHitsGray() {
        ServerWebExchange out = run(props(0, List.of(USER_ID)),
                MockServerHttpRequest.get("/message/x").build(), USER_ID);
        assertThat(tagOf(out)).isEqualTo("gray");
    }

    @Test
    void fullPercentageHitsGray() {
        ServerWebExchange out = run(props(100, List.of()),
                MockServerHttpRequest.get("/message/x").build(), USER_ID);
        assertThat(tagOf(out)).isEqualTo("gray");
    }

    @Test
    void zeroPercentageStaysStable() {
        ServerWebExchange out = run(props(0, List.of()),
                MockServerHttpRequest.get("/message/x").build(), USER_ID);
        assertThat(tagOf(out)).isNull();
    }

    @Test
    void anonymousNeverGrayEvenAtFullPercentage() {
        // 无 uid(既无 exchange 属性也无 X-User-Id 头)→ 只认显式头,比例不参与
        ServerWebExchange out = run(props(100, List.of()),
                MockServerHttpRequest.get("/auth/login").build(), null);
        assertThat(tagOf(out)).isNull();
    }

    @Test
    void userIdFromHeaderAlsoWorks() {
        ServerWebExchange out = run(props(0, List.of(USER_ID)),
                MockServerHttpRequest.get("/message/x").header("X-User-Id", USER_ID).build(), null);
        assertThat(tagOf(out)).isEqualTo("gray");
    }

    // ---- WebSocket 握手(im-connect / im-live):uid 走查询参数,无 X-User-Id 头 ----

    @Test
    void wsHandshakeUidFromQueryHitsWhitelist() {
        ServerWebExchange out = run(props(0, List.of(USER_ID)),
                MockServerHttpRequest.get("/im?uid=" + USER_ID).build(), null);
        assertThat(tagOf(out)).isEqualTo("gray");
    }

    @Test
    void wsHandshakeUidFromQueryHitsPercentage() {
        ServerWebExchange out = run(props(100, List.of()),
                MockServerHttpRequest.get("/live?uid=" + USER_ID).build(), null);
        assertThat(tagOf(out)).isEqualTo("gray");
    }

    @Test
    void wsHandshakeWithoutUidStaysStable() {
        // 匿名 WS 握手(无 uid 参数)→ 只认显式头,不参与白名单/比例
        ServerWebExchange out = run(props(100, List.of()),
                MockServerHttpRequest.get("/im").build(), null);
        assertThat(tagOf(out)).isNull();
    }
}
