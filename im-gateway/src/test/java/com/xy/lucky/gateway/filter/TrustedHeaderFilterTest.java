package com.xy.lucky.gateway.filter;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.gray.GrayProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrustedHeaderFilterTest {

    @Test
    void removesClientSuppliedTrustedHeadersOnPublicPaths() {
        GatewayAuthProperties authProperties = new GatewayAuthProperties();
        GrayProperties grayProperties = new GrayProperties();
        TrustedHeaderFilter filter = new TrustedHeaderFilter(authProperties, grayProperties);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/auth/login")
                .header(authProperties.getAuth().getUserHeader(), "forged-user")
                .header(grayProperties.getTagHeader(), "forged-lane")
                .header(grayProperties.getGrayHeader(), "canary")
                .build());

        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        assertThat(captor.getValue().getRequest().getHeaders()
                .get(authProperties.getAuth().getUserHeader())).isNull();
        assertThat(captor.getValue().getRequest().getHeaders()
                .get(grayProperties.getTagHeader())).isNull();
        assertThat(captor.getValue().getRequest().getHeaders().getFirst(grayProperties.getGrayHeader()))
                .isEqualTo("canary");
    }
}
