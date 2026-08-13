package com.xy.lucky.general.autoconfigure;

import com.xy.lucky.general.config.JacksonLongIdConfig;
import com.xy.lucky.general.config.LazyInitConfig;
import com.xy.lucky.general.config.LocaleConfig;
import com.xy.lucky.general.config.OpenApiConfig;
import com.xy.lucky.general.config.WebMvcConfig;
import com.xy.lucky.general.log.SlowRequestAspect;
import com.xy.lucky.general.response.service.I18nService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * Servlet Web 基础能力自动配置入口。
 *
 * <p>所有组件均显式导入，starter 不依赖业务应用扩大组件扫描范围。</p>
 */
@AutoConfiguration(afterName = "org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration")
@ConditionalOnClass(DispatcherServlet.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
        JacksonLongIdConfig.class,
        LazyInitConfig.class,
        LocaleConfig.class,
        OpenApiConfig.class,
        WebMvcConfig.class,
        SlowRequestAspect.class,
        I18nService.class
})
public class ImServletWebAutoConfiguration {
}
