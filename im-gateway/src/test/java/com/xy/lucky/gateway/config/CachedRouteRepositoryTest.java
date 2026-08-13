package com.xy.lucky.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CachedRouteRepositoryTest {

    @Test
    void parseStandardGatewayFilterArgsFromNacosYaml() {
        CachedRouteRepository repository = repository();

        List<RouteDefinition> routes = repository.parseYamlToRoutes("""
                spring:
                  cloud:
                    gateway:
                      server:
                        webflux:
                          routes:
                            - id: im-message
                              uri: lb://im-message
                              predicates:
                                - Path=/message/**
                                - Header=Upgrade,(?i)websocket
                              filters:
                                - StripPrefix=1
                                - name: RequestRateLimiter
                                  args:
                                    key-resolver: "#{@ipKeyResolver}"
                                    redis-rate-limiter.replenishRate: 30
                                    redis-rate-limiter.burstCapacity: 60
                                    redis-rate-limiter.requestedTokens: 1
                """);

        assertThat(routes).hasSize(1);
        RouteDefinition route = routes.getFirst();
        assertThat(route.getId()).isEqualTo("im-message");
        assertThat(route.getUri().toString()).isEqualTo("lb://im-message");
        assertThat(route.getPredicates()).hasSize(2);
        assertThat(route.getPredicates().getFirst()).satisfies(predicate -> {
            assertThat(predicate.getName()).isEqualTo("Path");
            assertThat(predicate.getArgs()).containsEntry("_genkey_0", "/message/**");
        });
        assertThat(route.getPredicates().get(1)).satisfies(predicate -> {
            assertThat(predicate.getName()).isEqualTo("Header");
            assertThat(predicate.getArgs())
                    .containsEntry("_genkey_0", "Upgrade")
                    .containsEntry("_genkey_1", "(?i)websocket");
        });
        assertThat(route.getFilters()).hasSize(2);
        assertThat(route.getFilters().getFirst().getName()).isEqualTo("StripPrefix");
        assertThat(route.getFilters().getFirst().getArgs()).containsEntry("_genkey_0", "1");
        assertThat(route.getFilters().get(1).getName()).isEqualTo("RequestRateLimiter");
        assertThat(route.getFilters().get(1).getArgs())
                .containsEntry("key-resolver", "#{@ipKeyResolver}")
                .containsEntry("redis-rate-limiter.replenishRate", "30")
                .containsEntry("redis-rate-limiter.burstCapacity", "60")
                .containsEntry("redis-rate-limiter.requestedTokens", "1");
    }

    @Test
    void rejectsDuplicateRouteIds() {
        CachedRouteRepository repository = repository();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> repository.parseYamlToRoutes("""
                spring:
                  cloud:
                    gateway:
                      server:
                        webflux:
                          routes:
                            - id: duplicate
                              uri: lb://first
                            - id: duplicate
                              uri: lb://second
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("重复");
    }

    private CachedRouteRepository repository() {
        return new CachedRouteRepository(null, org.mockito.Mockito.mock(ApplicationEventPublisher.class),
                new GatewayRouteProperties());
    }
}
