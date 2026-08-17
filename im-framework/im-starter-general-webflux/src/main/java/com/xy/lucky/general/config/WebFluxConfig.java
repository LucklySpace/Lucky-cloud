package com.xy.lucky.general.config;

import com.xy.lucky.general.response.handler.ResponseHandler;
import com.xy.lucky.general.version.PrefixedSemanticApiVersionParser;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.http.server.RequestPath;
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
        ResponseHandler handler = new ResponseHandler(
                serverCodecConfigurer.getWriters(),
                contentTypeResolver,
                reactiveAdapterRegistry,
                properties.getExcludePaths()
        );
        // 必须比 Spring 默认的 ResponseBodyResultHandler(order=100)更高优先级,否则谁先命中不确定:
        // 一旦默认处理器抢先,控制器的裸 Mono<VO>(如 im-business 的 chat/list → {items:[...]})会被直出、
        // 丢失统一 {code,data} 信封,客户端只认信封时会把整条响应吞成空(会话/好友/群列表全空)。
        // 取 99:仅压过默认 body 处理器,仍排在 ResponseEntity/ServerResponse(order=0)之后,不影响它们各自的返回类型
        //(本处理器 supports() 已排除 Result/ResponseEntity/Void/@ResponseNotIntercept,故只接管需要包装的裸返回值)。
        handler.setOrder(99);
        return handler;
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
