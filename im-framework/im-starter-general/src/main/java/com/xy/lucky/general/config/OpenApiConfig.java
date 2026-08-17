package com.xy.lucky.general.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
@ConditionalOnClass(name = {
        "org.springdoc.core.customizers.OpenApiCustomizer",
        "io.swagger.v3.oas.models.OpenAPI"
})
public class OpenApiConfig {

    @Value("${spring.application.name}")
    private String applicationName;

    @Value("${lucky.im.openapi.default-version:v1}")
    private String defaultApiVersion;

    @Bean
    @ConditionalOnMissingBean(OpenAPI.class)
    public OpenAPI springShopOpenAPI() {
        return new OpenAPI()
                .info(new Info().title(applicationName)
                        .description(applicationName + "接口文档")
                        .version("v1.0")
                        .license(new License().name("Apache 2.0").url("http://springdoc.org")));
    }

    @Bean
    public OperationCustomizer apiVersionOperationCustomizer() {
        return (operation, handlerMethod) -> {
            List<Parameter> parameters = operation.getParameters();
            if (parameters == null) {
                return operation;
            }
            parameters.stream()
                    .filter(parameter -> "version".equals(parameter.getName()) && "path".equals(parameter.getIn()))
                    .forEach(this::fillDefaultApiVersion);
            return operation;
        };
    }

    @Bean
    public OpenApiCustomizer apiVersionPathOpenApiCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            new ArrayList<>(openApi.getPaths().keySet()).stream()
                    .filter(this::isUnversionedApiPath)
                    .forEach(path -> openApi.getPaths().remove(path));
        };
    }

    private boolean isUnversionedApiPath(String path) {
        return path != null && path.startsWith("/api/") && !path.startsWith("/api/{version}/");
    }

    private void fillDefaultApiVersion(Parameter parameter) {
        parameter.setRequired(true);
        parameter.setExample(defaultApiVersion);
        if (parameter.getDescription() == null || parameter.getDescription().isBlank()) {
            parameter.setDescription("接口版本");
        }
        Schema<?> schema = parameter.getSchema();
        if (schema == null) {
            schema = new StringSchema();
            parameter.setSchema(schema);
        }
        schema.setDefault(defaultApiVersion);
        schema.setExample(defaultApiVersion);
    }
}
