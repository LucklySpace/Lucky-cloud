package com.xy.lucky.general.autoconfigure;

import com.xy.lucky.general.log.SlowRequestAspect;
import com.xy.lucky.general.response.service.I18nService;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ImServletWebAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ImServletWebAutoConfiguration.class))
            .withPropertyValues("spring.application.name=starter-contract-test");

    @Test
    void contributesServletInfrastructureWithoutComponentScanning() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(WebMvcConfigurer.class);
            assertThat(context).hasSingleBean(JsonMapperBuilderCustomizer.class);
            assertThat(context).hasSingleBean(OpenAPI.class);
            assertThat(context).hasSingleBean(SlowRequestAspect.class);
            assertThat(context).hasSingleBean(I18nService.class);
        });
    }

    @Test
    void validatesPathVersionWithoutAControllerVersionCondition() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        WebMvcAutoConfiguration.class,
                        ImServletWebAutoConfiguration.class))
                .withUserConfiguration(VersionedTestController.class)
                .withPropertyValues("spring.application.name=starter-version-test")
                .run(context -> {
                    MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

                    mockMvc.perform(get("/api/v1/test")).andExpect(status().isOk());
                    mockMvc.perform(get("/api/v2/test")).andExpect(status().isBadRequest());
                    mockMvc.perform(get("/api/release-1/test")).andExpect(status().isBadRequest());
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
