package com.xy.lucky.logging.config;

import com.xy.lucky.logging.trace.TraceWebFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.server.WebFilter;

/**
 * Reactive request trace auto configuration.
 */
@AutoConfiguration(after = ImLoggingAutoConfiguration.class)
@ConditionalOnClass(name = {"org.springframework.web.server.WebFilter", "reactor.core.publisher.Mono"})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
public class ImReactiveLoggingAutoConfiguration {

    @Bean
    public WebFilter traceWebFilter(LoggingProperties props) {
        return new TraceWebFilter(props);
    }
}
