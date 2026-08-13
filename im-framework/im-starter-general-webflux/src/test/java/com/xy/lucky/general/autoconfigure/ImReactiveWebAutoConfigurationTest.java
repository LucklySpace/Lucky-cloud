package com.xy.lucky.general.autoconfigure;

import com.xy.lucky.general.response.handler.ResponseHandler;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.codec.autoconfigure.CodecsAutoConfiguration;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.webflux.autoconfigure.WebFluxAutoConfiguration;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.result.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

class ImReactiveWebAutoConfigurationTest {

    private final ReactiveWebApplicationContextRunner contextRunner = new ReactiveWebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    CodecsAutoConfiguration.class,
                    WebFluxAutoConfiguration.class,
                    ImReactiveWebAutoConfiguration.class))
            .withPropertyValues("spring.application.name=starter-contract-test");

    @Test
    void contributesReactiveInfrastructureWithoutComponentScanning() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ResponseHandler.class);
            assertThat(context).hasSingleBean(OpenAPI.class);
            assertThat(context).hasSingleBean(RequestMappingHandlerMapping.class);
        });
    }

    @Test
    void validatesPathVersionWithoutAControllerVersionCondition() {
        contextRunner
                .withUserConfiguration(VersionedTestController.class)
                .run(context -> {
                    WebTestClient client = WebTestClient.bindToApplicationContext(context).build();

                    client.get().uri("/api/v1/test").exchange().expectStatus().isOk();
                    client.get().uri("/api/v2/test").exchange().expectStatus().isBadRequest();
                    client.get().uri("/api/release-1/test").exchange().expectStatus().isBadRequest();
                });
    }

    @RestController
    @RequestMapping("/api/{version}/test")
    static class VersionedTestController {

        @GetMapping
        String test() {
            return "ok";
        }
    }
}
