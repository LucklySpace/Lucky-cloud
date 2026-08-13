package com.xy.lucky.general.config;

import com.xy.lucky.general.version.PrefixedSemanticApiVersionParser;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.RequestPath;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ResponseHandlerProperties.class)
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer
                .usePathSegment(1, WebMvcConfig::isStandardApiPath)
                .usePathSegment(2, WebMvcConfig::isAuthApiPath)
                .usePathSegment(3, WebMvcConfig::isSystemAuthApiPath)
                .setVersionParser(new PrefixedSemanticApiVersionParser())
                .setVersionRequired(true)
                .addSupportedVersions("1")
                .detectSupportedVersions(false);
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
