package com.xy.lucky.auth.config;

import com.xy.lucky.auth.utils.RequestContextUtil;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * 可信反向代理配置：决定 {@link RequestContextUtil#resolveClientIp} 是否采信 {@code X-Real-IP} / {@code X-Forwarded-For}。
 *
 * <p>默认<b>空列表 = 不信任任何转发头</b>，客户端 IP 恒取 TCP 对端（与改造前行为一致）；
 * 只有 {@code remoteAddr} 命中此列表（IP 或 CIDR）时才解析转发头，否则直连客户端可伪造 IP 绕过限流/风控。
 * 生产必须显式配置网关/负载均衡所在网段，不要放开为 {@code 0.0.0.0/0}。
 */
@Slf4j
@Data
@Configuration
@ConfigurationProperties(prefix = "lucky.im.auth")
public class TrustedProxyProperties {

    /** 可信代理 IP / CIDR 列表（如 {@code 10.0.0.0/8}、{@code 192.168.1.10}）；空 = 不信任任何转发头。 */
    private List<String> trustedProxies = new ArrayList<>();

    /** 绑定完成后装载到静态工具，非法 CIDR 直接 fail-fast，避免带着错误的信任边界启动。 */
    @PostConstruct
    void install() {
        RequestContextUtil.configureTrustedProxies(trustedProxies);
        log.info("可信代理已装载: event=auth.proxy action=configure status=success count={} proxies={}",
                trustedProxies.size(), trustedProxies);
    }
}
