package com.xy.lucky.security.config;

import com.xy.lucky.security.SecurityAuthProperties;
import com.xy.lucky.security.filter.TokenAuthenticationFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.SecurityFilterChain;

/** Spring Security 默认认证链自动配置；业务声明自己的 {@link SecurityFilterChain} 时自动退让。 */
@AutoConfiguration(afterName = "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration")
@ConditionalOnClass(SecurityFilterChain.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(SecurityAuthProperties.class)
@Import({BaseWebSecurityConfig.class, TokenAuthenticationFilter.class})
public class ImSecurityAutoConfiguration {
}
