package com.xy.lucky.business.config;

import com.xy.lucky.business.web.CurrentUserIdArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.WebFluxConfigurer;
import org.springframework.web.reactive.result.method.annotation.ArgumentResolverConfigurer;

/**
 * 注册 {@link CurrentUserIdArgumentResolver}，使控制器可用 {@code @CurrentUserId Long} 拿到可信当前用户 ID。
 */
@Configuration
@RequiredArgsConstructor
public class BusinessWebFluxConfig implements WebFluxConfigurer {

    private final CurrentUserIdArgumentResolver currentUserIdArgumentResolver;

    @Override
    public void configureArgumentResolvers(ArgumentResolverConfigurer configurer) {
        configurer.addCustomResolver(currentUserIdArgumentResolver);
    }
}
