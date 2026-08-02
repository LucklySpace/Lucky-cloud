package com.xy.lucky.gateway.config;

import com.xy.lucky.core.constants.IMConstant;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关安全与认证配置属性
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.gateway.security")
public class GatewayAuthProperties {

    /**
     * 是否启用网关安全校验
     */
    private boolean enabled = true;

    /**
     * 白名单路径（不进行任何安全校验）
     */
    private List<String> ignore = new ArrayList<>();

    /**
     * 认证相关配置
     */
    private Auth auth = new Auth();

    /**
     * IP 频控与黑名单配置
     */
    private IpGuard ipGuard = new IpGuard();

    /**
     * 接口签名验证配置
     */
    private ApiSign sign = new ApiSign();

    // 兼容旧命名或快捷访问
    @Deprecated
    public Auth getAuth() {
        return auth;
    }

    @Data
    public static class Auth {
        private boolean enabled = true;
        private String header = IMConstant.AUTH_TOKEN_HEADER;
        private String bearerPrefix = IMConstant.BEARER_PREFIX;
        private String accessTokenParam = IMConstant.ACCESS_TOKEN_PARAM;
        private String userHeader = "X-User-Id";

        /**
         * 令牌黑名单校验（对接 Redis）
         */
        private boolean checkBlacklistEnabled = true;
        private String blacklistKeyPrefix = "auth:token:blacklist:";

        /**
         * 令牌版本校验（对接 Redis）：与 im-auth 的版本递增批量失效对齐——改密码/强制全端登出后，
         * 版本落后的旧令牌应在网关这个强制点即时被拒，而非通行至自然过期。
         */
        private boolean checkTokenVersionEnabled = true;

        /**
         * 防重放保护
         */
        private boolean replayProtectionEnabled = true;
        private String nonceHeader = "X-Nonce";
        private String timestampHeader = "X-Timestamp";
        private long nonceTtlSeconds = 300;
        private long timestampWindowSeconds = 300;

        /**
         * Swagger 调试放行，仅用于开发/测试环境。开启后，来自 doc.html / swagger-ui 的 Try it out 请求
         * 不校验 JWT，并可注入一个固定调试用户给下游服务。生产环境必须保持关闭。
         */
        private boolean swaggerTryoutBypassEnabled = false;
        private String swaggerTryoutUserId = "";
    }

    @Data
    public static class IpGuard {
        private boolean enabled = true;
        private long windowSeconds = 5;
        private long maxRequests = 100;
        private long banSeconds = 600;

        /**
         * 允许提供 X-Real-IP 的直接上游代理。只有 TCP 对端命中该精确列表时才信任转发头，
         * 防止客户端直连 Gateway 时伪造来源 IP。默认覆盖本机 Nginx。
         */
        private List<String> trustedProxies = new ArrayList<>(List.of("127.0.0.1", "::1"));

        /**
         * 在 violationWindowSeconds 内累计多少个“独立限流窗口”后才封禁 IP。
         * 单个窗口内无论超出多少请求都只记一次，避免客户端启动同步突发直接触发全局封禁。
         * 小于等于 0 表示仅限流、不自动封禁。
         */
        private long banAfterViolations = 5;

        /**
         * 限流违规累计窗口；超时后历史违规自动清零。
         */
        private long violationWindowSeconds = 300;

        /**
         * 布隆过滤器配置（用于超大规模黑名单快速过滤）
         */
        private Bloom bloom = new Bloom();

        @Data
        public static class Bloom {
            private boolean enabled = true;
            private double errorRate = 0.0001;
            private long capacity = 1000000;
            private long ttlHours = 24;
        }
    }

    @Data
    public static class ApiSign {
        private boolean enabled = false;
        private long expireTimeSeconds = 300;
        private String secretKeyPrefix = "auth:sign:secret:";
    }
}
