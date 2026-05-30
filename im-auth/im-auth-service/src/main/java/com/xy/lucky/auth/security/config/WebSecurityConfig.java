package com.xy.lucky.auth.security.config;

import com.xy.lucky.auth.security.provider.MobileAuthenticationProvider;
import com.xy.lucky.auth.security.provider.QrScanAuthenticationProvider;
import com.xy.lucky.auth.security.provider.UsernamePasswordAuthenticationProvider;
import com.xy.lucky.security.SecurityAuthProperties;
import com.xy.lucky.security.filter.TokenAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Collections;
import java.util.List;

/**
 * Spring Security 核心安全配置
 *
 * <p>职责：
 * <ul>
 *   <li>注册多认证提供者（账号密码、手机验证码、二维码扫码）</li>
 *   <li>配置 JWT 过滤器、CORS、路径白名单</li>
 *   <li>禁用 CSRF（使用无状态 JWT，不依赖 Session）</li>
 * </ul>
 */
@Configuration
@RequiredArgsConstructor
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfig {

    private final UsernamePasswordAuthenticationProvider usernamePasswordAuthenticationProvider;
    private final QrScanAuthenticationProvider qrScanAuthenticationProvider;
    private final MobileAuthenticationProvider mobileAuthenticationProvider;
    private final TokenAuthenticationFilter tokenAuthenticationFilter;
    private final SecurityAuthProperties securityAuthProperties;

    /**
     * 注册多认证提供者的 AuthenticationManager
     *
     * <p>按顺序注册：手机验证码 → 账号密码 → 二维码扫码。
     * {@link ProviderManager} 会依次尝试各提供者，直到有一个成功处理。
     *
     * @return AuthenticationManager
     */
    @Bean
    public AuthenticationManager authenticationManager() {
        List<AuthenticationProvider> providers = List.of(
                mobileAuthenticationProvider,
                usernamePasswordAuthenticationProvider,
                qrScanAuthenticationProvider
        );
        return new ProviderManager(providers);
    }

    /**
     * HTTP 安全过滤链配置
     *
     * <p>策略说明：
     * <ul>
     *   <li>白名单路径（配置于 {@code auth.ignore}）直接放行，无需令牌</li>
     *   <li>其余路径经由 {@link TokenAuthenticationFilter}：先校验 JWT，
     *       再按需执行 {@link com.xy.lucky.security.policy.AccessTokenPolicy}（im-auth 绑定黑名单与令牌版本）</li>
     *   <li>禁用 CSRF：JWT 本身已具备防伪造能力，无需 Session-Cookie 机制</li>
     *   <li>CORS 委托给 {@link #corsConfigurationSource()} 集中管理</li>
     * </ul>
     *
     * @param http HttpSecurity
     * @return SecurityFilterChain
     */
    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(registry ->
                        registry.requestMatchers(securityAuthProperties.getIgnore()).permitAll()
                                .anyRequest().authenticated()
                )
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .addFilterBefore(tokenAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * CORS 全局配置
     *
     * <p>当前配置允许所有来源，适用于开发/内网环境。生产环境应收紧为具体域名白名单。
     *
     * @return CorsConfigurationSource
     */
    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedHeaders(Collections.singletonList("*"));
        config.setAllowedMethods(Collections.singletonList("*"));
        config.setAllowedOrigins(Collections.singletonList("*"));
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
