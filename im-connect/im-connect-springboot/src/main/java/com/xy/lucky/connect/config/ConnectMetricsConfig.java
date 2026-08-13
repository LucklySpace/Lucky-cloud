package com.xy.lucky.connect.config;

import com.xy.lucky.connect.count.PortConnectionCounterTemplate;
import com.xy.lucky.connect.netty.ConnectionLimitHandler;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * im-connect 的 Prometheus 指标注册表。
 * <p>连接层是 Netty 服务、无 Spring MVC/actuator，故自建 {@link PrometheusMeterRegistry}：绑定 JVM/系统指标，
 * 并把连接层已有的运行时计数（在线连接、限流拒绝、心跳跟踪/续租队列）注册为 gauge。
 * 由 {@code ConnectHealthHandler} 的内嵌 HTTP {@code GET /metrics} 暴露，补上连接层盲区。
 */
@Configuration
public class ConnectMetricsConfig {

    @Bean(destroyMethod = "close")
    public PrometheusMeterRegistry connectMeterRegistry(@Value("${spring.application.name:im-connect}") String application,
                                                        @Value("${brokerId:}") String brokerId) {
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        registry.config().commonTags("application", application, "broker", brokerId == null ? "" : brokerId);

        // JVM / 系统（供 Grafana JVM(Micrometer) 面板与 im-alerts 规则使用）
        new JvmMemoryMetrics().bindTo(registry);
        new JvmGcMetrics().bindTo(registry);
        new JvmThreadMetrics().bindTo(registry);
        new ClassLoaderMetrics().bindTo(registry);
        new ProcessorMetrics().bindTo(registry);
        new UptimeMetrics().bindTo(registry);

        return registry;
    }

    /**
     * 在注册表创建完成后再绑定业务运行时指标。
     * <p>注册表本身会被 Kafka 的 Micrometer 监控基础设施提前使用，因此不能反向依赖连接层业务 Bean；
     * 否则会形成 Kafka -> MeterRegistry -> 心跳/清理链路 -> Kafka 的循环依赖。</p>
     */
    @Bean
    public SmartInitializingSingleton connectRuntimeMetrics(PrometheusMeterRegistry registry,
                                                            ConnectionLimitHandler connectionLimitHandler,
                                                            HeartbeatTimeoutWheel heartbeatTimeoutWheel,
                                                            RouteHeartbeatBatcher routeHeartbeatBatcher) {
        return () -> {
            // 连接层自定义指标（复用已有运行时计数）
            Gauge.builder("im_connect_connections_node", ConnectMetricsConfig::nodeConnections)
                    .description("本节点全部端口的实时在线长连接数").register(registry);
            Gauge.builder("im_connect_connections_raw", connectionLimitHandler,
                            ConnectionLimitHandler::getCurrentConnections)
                    .description("底层已建立连接数（未必都已鉴权）").register(registry);
            Gauge.builder("im_connect_connections_rejected_total", connectionLimitHandler,
                            ConnectionLimitHandler::getRejectedConnections)
                    .description("累计被限流拒绝的连接数").register(registry);
            Gauge.builder("im_connect_heartbeat_tracked", heartbeatTimeoutWheel,
                            HeartbeatTimeoutWheel::getTrackedConnections)
                    .description("心跳时间轮跟踪的连接数").register(registry);
            Gauge.builder("im_connect_heartbeat_refresh_queue", routeHeartbeatBatcher,
                            RouteHeartbeatBatcher::getQueueSize)
                    .description("心跳续租批处理队列积压").register(registry);
        };
    }

    private static int nodeConnections() {
        return PortConnectionCounterTemplate.getAllConnectionCounts().values()
                .stream().mapToInt(AtomicInteger::get).sum();
    }
}
