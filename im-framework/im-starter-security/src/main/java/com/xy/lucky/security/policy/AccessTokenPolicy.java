package com.xy.lucky.security.policy;

/**
 * 在 JWT 通过签名与基础校验（例如 {@code JwtUtil.validate}）
 * 之后执行的访问令牌策略，用于业务层吊销、版本一致性等校验。
 *
 * <p>未注册 Bean 时，过滤器跳过该步骤，兼容仅依赖 Starter 的微服务模块。
 */
@FunctionalInterface
public interface AccessTokenPolicy {

    /**
     * @param accessToken 明文访问令牌（已去掉 Bearer 前缀）
     * @return {@code true} 表示允许继续访问
     */
    boolean verify(String accessToken);
}
