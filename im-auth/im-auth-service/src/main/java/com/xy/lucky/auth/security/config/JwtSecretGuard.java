package com.xy.lucky.auth.security.config;

import com.xy.lucky.core.utils.JwtUtil;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * JWT 签名密钥启动守卫。
 *
 * <p>{@link JwtUtil} 在既未配 {@code -Dim.jwt.secret} 也未配环境变量 {@code IM_JWT_SECRET} 时，
 * 回退到仓库里的<b>公开内置默认密钥</b>。生产用它 = 签名密钥人人可见 → 任何人可伪造任意用户令牌、
 * 认证彻底失守。此守卫在 auth（令牌签发方）启动时校验：
 * <ul>
 *   <li>prod 环境仍用默认密钥 → <b>fail-fast 拒绝启动</b>，从部署环节堵死不安全配置；</li>
 *   <li>非 prod → 高声 WARN，本地/联调放行，但提示上线前必须注入强密钥。</li>
 * </ul>
 * auth 是令牌唯一签发方，它拒绝启动即可阻断整条链路以弱密钥上线。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtSecretGuard {

    private static final String PROD_PROFILE = "prod";

    private final Environment environment;

    @PostConstruct
    void verify() {
        check(JwtUtil.isUsingDefaultSecret(), isProdProfile());
    }

    /** 独立出纯逻辑便于单测（不依赖测试 JVM 的真实密钥/环境）。 */
    void check(boolean usingDefaultSecret, boolean prodProfile) {
        if (!usingDefaultSecret) {
            return;
        }
        String base = "JWT 仍在使用内置默认签名密钥——该密钥是仓库公开常量，生产用它等于任何人可伪造任意用户令牌。"
                + "请通过环境变量 IM_JWT_SECRET（或 -Dim.jwt.secret）注入 ≥32 字节的强随机密钥。";
        if (prodProfile) {
            throw new IllegalStateException("[FATAL][SECURITY] " + base + " 已拒绝以不安全配置在 prod 启动。");
        }
        log.warn("[SECURITY] {} 当前为非 prod 环境，暂放行；上线前务必配置。", base);
    }

    private boolean isProdProfile() {
        return Arrays.asList(environment.getActiveProfiles()).contains(PROD_PROFILE);
    }
}
