package com.xy.lucky.general.autoconfigure;

import com.xy.lucky.general.config.JacksonLongIdConfig;
import com.xy.lucky.general.config.LazyInitConfig;
import com.xy.lucky.general.config.LocaleConfig;
import com.xy.lucky.general.config.OpenApiConfig;
import com.xy.lucky.general.config.WebFluxConfig;
import com.xy.lucky.general.log.SlowRequestAspect;
import com.xy.lucky.general.response.service.I18nService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;
import org.springframework.web.reactive.DispatcherHandler;

/**
 * Reactive Web 基础能力自动配置入口。
 *
 * <p>与 Servlet starter 保持相同能力边界，但通过 WebApplication 条件严格互斥。</p>
 */
@AutoConfiguration(afterName = "org.springframework.boot.webflux.autoconfigure.WebFluxAutoConfiguration")
@ConditionalOnClass(DispatcherHandler.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
@Import({
        JacksonLongIdConfig.class,
        LazyInitConfig.class,
        LocaleConfig.class,
        OpenApiConfig.class,
        WebFluxConfig.class,
        SlowRequestAspect.class,
        I18nService.class
})
public class ImReactiveWebAutoConfiguration {
}
