package com.xy.lucky.logging.config;

import com.xy.lucky.logging.trace.TraceIdFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

/**
 * Servlet request trace auto configuration.
 */
@AutoConfiguration(after = ImLoggingAutoConfiguration.class)
@ConditionalOnClass(name = {"jakarta.servlet.Filter", "org.springframework.boot.web.servlet.FilterRegistrationBean"})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ImServletLoggingAutoConfiguration {

    @Bean
    public FilterRegistrationBean<TraceIdFilter> traceIdFilterRegistration(LoggingProperties props) {
        TraceIdFilter filter = new TraceIdFilter(
                props.getTraceHeader(),
                props.getSpanHeader(),
                props.getRequestHeader(),
                props.getUserHeader(),
                props.getGrayHeader(),
                props.getMdcTraceIdKey(),
                props.getMdcSpanIdKey(),
                props.getMdcRequestIdKey(),
                props.getMdcUserIdKey(),
                props.getMdcGrayKey(),
                props.isRequestLogEnabled(),
                props.getRequestLogSampleRate(),
                props.getSlowRequestThresholdMs(),
                props.getMaxUserAgentLength());
        FilterRegistrationBean<TraceIdFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setName("imTraceIdFilter");
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
