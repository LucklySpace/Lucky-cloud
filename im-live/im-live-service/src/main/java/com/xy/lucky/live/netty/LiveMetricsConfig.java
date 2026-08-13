package com.xy.lucky.live.netty;

import com.xy.lucky.live.call.CallSessionManager;
import com.xy.lucky.live.room.CallRoomManager;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * im-live 的 Prometheus 指标注册表。
 * <p>通话信令是 Netty 服务、无 actuator，故自建 {@link PrometheusMeterRegistry}：绑定 JVM/系统指标，
 * 并把活跃通话会话数、活跃房间数注册为 gauge，补上通话层盲区。由 {@code LiveAuthHandler} 的内嵌
 * HTTP {@code GET /metrics}（鉴权前短路）暴露。
 */
@Configuration
public class LiveMetricsConfig {

    @Bean(destroyMethod = "close")
    public PrometheusMeterRegistry liveMeterRegistry(ObjectProvider<CallSessionManager> callSessionManagers,
                                                     ObjectProvider<CallRoomManager> callRoomManagers,
                                                     @Value("${spring.application.name:im-live}") String application) {
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        registry.config().commonTags("application", application);

        new JvmMemoryMetrics().bindTo(registry);
        new JvmGcMetrics().bindTo(registry);
        new JvmThreadMetrics().bindTo(registry);
        new ClassLoaderMetrics().bindTo(registry);
        new ProcessorMetrics().bindTo(registry);
        new UptimeMetrics().bindTo(registry);

        Gauge.builder("im_live_call_sessions_active", callSessionManagers,
                        provider -> activeSessionCount(provider.getIfAvailable()))
                .description("当前活跃通话会话数（含振铃中）").register(registry);
        Gauge.builder("im_live_call_rooms_active", callRoomManagers,
                        provider -> activeRoomCount(provider.getIfAvailable()))
                .description("当前活跃通话房间数").register(registry);
        return registry;
    }

    private static double activeSessionCount(CallSessionManager manager) {
        return manager == null ? 0 : manager.activeSessionCount();
    }

    private static double activeRoomCount(CallRoomManager manager) {
        return manager == null ? 0 : manager.activeRoomCount();
    }
}
