package com.xy.lucky.logging.actuator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局注入 Actuator 健康检查默认配置，让所有服务开箱即用地具备 k8s 探针能力。
 * <p>
 * 统一开启：{@code /actuator/health}（含存活/就绪分组 {@code /health/liveness}、{@code /health/readiness}），
 * 供负载均衡、Nacos 及 Kubernetes liveness/readiness 探针访问。
 * <p>
 * 以最低优先级（{@code addLast}）加入属性源：仅作为「默认值」，各服务的 application.yml / Nacos 配置可随时覆盖
 * （如 im-message 额外暴露 prometheus）。对没有 Web 容器 / 未引入 actuator 的纯 Netty 服务（im-connect、im-live），
 * 这些属性是惰性的、不产生任何副作用。
 */
public class ActuatorDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String SOURCE_NAME = "imActuatorHealthDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getPropertySources().contains(SOURCE_NAME)) {
            return;
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        // 暴露 health/info/prometheus：prometheus 仅输出指标（无 env/beans/heapdump 等敏感信息），
        // 引入 micrometer-registry-prometheus 的服务即可被 Prometheus 抓取；未引入则该端点惰性不出现。
        defaults.put("management.endpoints.web.exposure.include", "health,info,prometheus");
        // 开启 liveness/readiness 探针端点：/actuator/health/liveness、/actuator/health/readiness
        defaults.put("management.endpoint.health.probes.enabled", true);
        // 健康详情仅对已鉴权请求展示，未鉴权只回 UP/DOWN
        defaults.put("management.endpoint.health.show-details", "when_authorized");
        // 显式启用存活/就绪状态指示器（非 k8s 环境也生效，便于本地/裸机探活）
        defaults.put("management.health.livenessstate.enabled", true);
        defaults.put("management.health.readinessstate.enabled", true);
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, defaults));
    }

    @Override
    public int getOrder() {
        // 最低优先级，确保只作为默认值、可被任何显式配置覆盖
        return Ordered.LOWEST_PRECEDENCE;
    }
}
