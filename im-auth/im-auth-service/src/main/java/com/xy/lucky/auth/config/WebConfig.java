package com.xy.lucky.auth.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Spring MVC 消息转换器配置
 *
 * <p>显式注册 {@link ByteArrayHttpMessageConverter}，确保 springdoc（Knife4j）的
 * 字节流响应（如 Swagger UI 资源文件）能被正常处理，否则会因找不到合适的 MessageConverter
 * 而返回 406 错误。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void configureMessageConverters(List<HttpMessageConverter<?>> converters) {
        converters.add(new ByteArrayHttpMessageConverter());
        converters.add(new MappingJackson2HttpMessageConverter());
    }
}