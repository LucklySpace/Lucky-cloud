package com.xy.lucky.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GatewayCorsPropertiesTest {

    @Test
    void productionDefaultsOnlyAllowPackagedTauriWebViews() {
        GatewayCorsProperties properties = new GatewayCorsProperties();

        assertThat(properties.getAllowedOrigins())
                .containsExactly("tauri://localhost", "http://tauri.localhost")
                .noneMatch(origin -> origin.contains("*") || origin.contains("localhost:1420"));
    }

    @Test
    void commaSeparatedEnvironmentValueBindsToExactOrigins() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource();
        source.put("lucky.im.gateway.cors.allowed-origins",
                "http://localhost:1420,tauri://localhost,http://tauri.localhost");

        GatewayCorsProperties properties = new Binder(source)
                .bind("lucky.im.gateway.cors", Bindable.of(GatewayCorsProperties.class))
                .orElseThrow(() -> new AssertionError("CORS properties were not bound"));

        assertThat(properties.getAllowedOrigins()).containsExactly(
                "http://localhost:1420", "tauri://localhost", "http://tauri.localhost");
    }

    @Test
    void corsConfigurationAllowsOnlyConfiguredOriginsWithoutCookies() {
        GatewayCorsProperties properties = new GatewayCorsProperties();
        properties.setAllowedOrigins(List.of(
                "http://localhost:1420", "tauri://localhost", "http://tauri.localhost"));

        CorsConfiguration cors = GatewayCorsConfiguration.createCorsConfiguration(properties);

        assertThat(cors.checkOrigin("tauri://localhost")).isEqualTo("tauri://localhost");
        assertThat(cors.checkOrigin("http://localhost:1420")).isEqualTo("http://localhost:1420");
        assertThat(cors.checkOrigin("https://evil.example")).isNull();
        assertThat(cors.getAllowCredentials()).isFalse();
    }

    @Test
    void wildcardAndUrlPathsFailClosed() {
        GatewayCorsProperties properties = new GatewayCorsProperties();

        assertThatThrownBy(() -> properties.setAllowedOrigins(List.of("*")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Wildcard");
        assertThatThrownBy(() -> properties.setAllowedOrigins(List.of("https://app.example/path")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid exact CORS origin");
    }

    @Test
    void preflightAllowsLuckyClientAndRejectsUnknownWebsite() {
        GatewayCorsProperties properties = new GatewayCorsProperties();
        properties.setAllowedOrigins(List.of("http://localhost:1420", "tauri://localhost"));
        CorsWebFilter filter = new GatewayCorsConfiguration().corsWebFilter(properties);
        MockServerWebExchange allowed = MockServerWebExchange.from(MockServerHttpRequest
                .options("http://gateway.local/auth/api/v1/auth/publickey")
                .header(HttpHeaders.ORIGIN, "http://localhost:1420")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .build());
        filter.filter(allowed, exchange -> exchange.getResponse().setComplete()).block();

        // MockServerHttpResponse leaves a successful, implicitly completed response status unset (HTTP 200).
        assertThat(allowed.getResponse().getStatusCode()).isNull();
        assertThat(allowed.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .isEqualTo("http://localhost:1420");
        assertThat(allowed.getResponse().getHeaders().containsHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                .isFalse();

        MockServerWebExchange rejected = MockServerWebExchange.from(MockServerHttpRequest
                .options("http://gateway.local/auth/api/v1/auth/publickey")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .build());
        filter.filter(rejected, exchange -> exchange.getResponse().setComplete()).block();

        assertThat(rejected.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(rejected.getResponse().getHeaders().containsHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .isFalse();
    }
}
