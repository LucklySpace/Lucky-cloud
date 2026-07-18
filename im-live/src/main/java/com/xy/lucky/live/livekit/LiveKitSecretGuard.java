package com.xy.lucky.live.livekit;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;

/**
 * LiveKit 签名密钥启动守卫（对标 im-auth {@code JwtSecretGuard}）。
 *
 * <p>{@link LiveKitTokenProvider} 用 {@code lucky.im.live.livekit.api-secret} 以 HS256 签发 LiveKit
 * 接入 token（{@code roomJoin+canPublish+canSubscribe}）。该密钥若用<b>仓库公开常量</b>
 * （代码/@Value 内置 {@code "secret"}，或 application.yml 里内置的默认值），生产环境下等于任何人
 * 都能伪造任意 room + identity 的 token → 绕过入会鉴权、窃听/注入任意通话。此守卫在启动时校验：
 * <ul>
 *   <li>prod 且启用了 LiveKit 且仍用公开/弱密钥 → <b>fail-fast 拒绝启动</b>，从部署环节堵死；</li>
 *   <li>非 prod → 高声 WARN，本地/联调放行；</li>
 *   <li>provider 明确为 srs（未启用 LiveKit）→ 该密钥不参与签发，跳过。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LiveKitSecretGuard {

    private static final String PROD_PROFILE = "prod";
    private static final String SRS_PROVIDER = "srs";

    /** 仓库公开的默认/弱密钥：代码内置 "secret" + application.yml 内置默认值。生产用它 = 可伪造 token。 */
    private static final Set<String> PUBLIC_SECRETS = Set.of(
            "secret",
            "IqWwfyPWlpprnCKQ58HBLzG-Sf34HJkB");

    private final Environment environment;

    @Value("${lucky.im.live.livekit.api-secret:secret}")
    private String apiSecret;

    @Value("${lucky.im.live.media.provider:livekit}")
    private String mediaProvider;

    @PostConstruct
    void verify() {
        check(apiSecret, isLiveKitActive(mediaProvider), isProdProfile());
    }

    /** 独立出纯逻辑便于单测（不依赖测试 JVM 的真实密钥/环境）。 */
    void check(String apiSecret, boolean liveKitActive, boolean prodProfile) {
        if (!liveKitActive || !isPublicSecret(apiSecret)) {
            return;
        }
        String base = "LiveKit 仍在使用公开/弱 api-secret——该值是仓库公开常量，生产用它等于任何人可伪造 "
                + "LiveKit token（任意 room+identity）→ 绕过入会鉴权窃听/注入任意通话。"
                + "请通过环境变量 LIVEKIT_API_SECRET 注入与 livekit.yaml 一致的强随机密钥。";
        if (prodProfile) {
            throw new IllegalStateException("[FATAL][SECURITY] " + base + " 已拒绝以不安全配置在 prod 启动。");
        }
        log.warn("[SECURITY] {} 当前为非 prod 环境，暂放行；上线前务必配置。", base);
    }

    /**
     * 是否启用了 LiveKit。{@code MediaSessionService} 对未知/缺省 provider 回退 livekit，
     * 故只有显式配置 {@code srs} 才算未启用 LiveKit（此时本密钥不参与签发）。
     */
    static boolean isLiveKitActive(String provider) {
        return provider == null || !SRS_PROVIDER.equalsIgnoreCase(provider.trim());
    }

    private static boolean isPublicSecret(String secret) {
        return secret == null || secret.isBlank() || PUBLIC_SECRETS.contains(secret.trim());
    }

    private boolean isProdProfile() {
        return Arrays.asList(environment.getActiveProfiles()).contains(PROD_PROFILE);
    }
}
