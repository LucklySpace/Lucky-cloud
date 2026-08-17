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

    @Data
    public static class Auth {
        private boolean enabled = true;
        private String header = IMConstant.AUTH_TOKEN_HEADER;
        private String bearerPrefix = IMConstant.BEARER_PREFIX;
        private String userHeader = "X-User-Id";

        /**
         * 由目标服务校验令牌的路径。用于系统后台等独立认证域，网关只透传 Authorization，
         * 不使用 IM 客户端令牌规则重复解析。
         */
        private List<String> delegatedPaths = new ArrayList<>();

        /**
         * 令牌黑名单校验（对接 Redis）
         */
        private boolean checkBlacklistEnabled = true;

        /**
         * 进程内 token 鉴权缓存：命中即跳过验签 + 黑名单 + 版本校验（防重放 nonce 仍每请求校验），
         * 削减高频热路径的重复验签与 Redis 读放大。代价=撤销延迟：登出/改密/强制下线/封禁在网关
         * 最长延迟 {@code tokenCacheTtlSeconds} 生效（有上限、可关）。缓存条目还受令牌真实 exp 约束，
         * 绝不把已过期令牌判为有效。仅缓存「校验通过」的正结果。
         */
        private boolean tokenCacheEnabled = true;
        /**
         * 缓存 TTL（秒）：撤销延迟窗口上限。默认 10 秒。
         */
        private long tokenCacheTtlSeconds = 10;
        /**
         * 缓存最大条目数（LRU 驱逐），约等于 TTL 窗口内活跃令牌数上限。
         */
        private long tokenCacheMaxSize = 100_000;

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
        private int maxBodyBytes = 1024 * 1024;
        private String secretKeyPrefix = "auth:sign:secret:";
    }
}
