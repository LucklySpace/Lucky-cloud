package com.xy.lucky.general.config;

import com.xy.lucky.general.response.handler.ResponseHandler;
import com.xy.lucky.general.version.PrefixedSemanticApiVersionParser;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.server.RequestPath;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;
import org.springframework.web.reactive.config.ApiVersionConfigurer;
import org.springframework.web.reactive.config.WebFluxConfigurer;
import org.springframework.web.reactive.result.method.annotation.ResponseBodyResultHandler;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ResponseHandlerProperties.class)
public class WebFluxConfig implements WebFluxConfigurer {

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer
                .usePathSegment(1, WebFluxConfig::isStandardApiPath)
                .usePathSegment(2, WebFluxConfig::isAuthApiPath)
                .usePathSegment(3, WebFluxConfig::isSystemAuthApiPath)
                .setVersionParser(new PrefixedSemanticApiVersionParser())
                .setVersionRequired(true)
                .addSupportedVersions("1")
                .detectSupportedVersions(false);
    }

    @Bean
    @Primary
    public ResponseBodyResultHandler resultHandler(@Qualifier("webFluxAdapterRegistry") ReactiveAdapterRegistry reactiveAdapterRegistry,
                                                   ServerCodecConfigurer serverCodecConfigurer,
                                                   @Qualifier("webFluxContentTypeResolver") RequestedContentTypeResolver contentTypeResolver,
                                                   ResponseHandlerProperties properties) {
        return new ResponseHandler(
                serverCodecConfigurer.getWriters(),
                contentTypeResolver,
                reactiveAdapterRegistry,
                properties.getExcludePaths()
        );
    }

    private static boolean isStandardApiPath(RequestPath path) {
        return path.pathWithinApplication().value().startsWith("/api/");
    }

    private static boolean isAuthApiPath(RequestPath path) {
        return path.pathWithinApplication().value().startsWith("/auth/api/");
    }

    private static boolean isSystemAuthApiPath(RequestPath path) {
        return path.pathWithinApplication().value().startsWith("/system/auth/api/");
    }
}
