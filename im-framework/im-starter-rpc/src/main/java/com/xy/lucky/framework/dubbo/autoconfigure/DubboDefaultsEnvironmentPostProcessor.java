package com.xy.lucky.framework.dubbo.autoconfigure;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局注入 Dubbo 默认配置，为所有依赖本 starter 的服务开箱即用。
 * <p>
 * <b>关闭 Dubbo QoS 管理服务</b>（{@code dubbo.application.qos-enable=false}）。QoS 是一个 telnet
 * 诊断/管理端口，默认监听 {@code 22222}。单机同时启动多个 Dubbo 服务（本地开发、或同一宿主/容器）时，
 * 第二个及以后的服务会因端口已被占用抛：
 * <pre>
 * org.apache.dubbo.qos.server.QosBindException: qos-server can not bind localhost:22222
 * Caused by: java.net.BindException: Address already in use
 * </pre>
 * 直接导致启动失败。本项目未使用 QoS 的任何命令，故统一默认关闭——一次修复所有服务，
 * 且生产（每服务独占宿主）与开发（单机多服务）行为一致。
 * <p>
 * 以最低优先级（{@code addLast}）作为「默认值」加入属性源：仅当服务自身未显式配置时生效。
 * 个别服务若确需 QoS，在自身 application.yml / Nacos 配置里覆盖开启并指定<b>唯一</b>端口即可：
 * <pre>
 * dubbo:
 *   application:
 *     qos-enable: true
 *     qos-port: 22223   # 每个服务用不同端口，避免再次冲突
 * </pre>
 * 同时关闭 Dubbo 与 Spring Cloud Nacos Discovery 启动期强校验。Nacos 短暂不可用时，服务应先完成
 * Spring 容器启动并等待客户端自身重连，而不是直接退出；这对本地开发、灰度发布和中间件滚动重启都更稳。
 * 这些值都是默认值，可在生产 Nacos 或模块 yml 中按需覆盖。
 */
public class DubboDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String SOURCE_NAME = "imDubboDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getPropertySources().contains(SOURCE_NAME)) {
            return;
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        // 关闭 QoS 管理服务，避免单机多服务抢占 22222 端口导致启动失败
        defaults.put("dubbo.application.qos-enable", false);
        // 中间件不可用不应阻断 Spring Boot 启动，Dubbo 后续会按自身重连策略恢复。
        defaults.put("dubbo.registry.check", false);
        defaults.put("dubbo.config-center.check", false);
        defaults.put("dubbo.metadata-report.check", false);
        // Spring Cloud Nacos Discovery 注册失败时默认容错，避免本地或中间件滚动重启期间直接终止进程。
        defaults.put("spring.cloud.nacos.discovery.fail-fast", false);
        defaults.put("spring.cloud.nacos.discovery.failure-tolerance-enabled", true);
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, defaults));
    }

    @Override
    public int getOrder() {
        // 最低优先级，确保仅作默认值，可被任何显式配置覆盖
        return Ordered.LOWEST_PRECEDENCE;
    }
}
