package com.xy.lucky.auth.service;

import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Optional;

/**
 * 令牌管理服务接口，负责 Token 的签发、刷新、校验与撤销
 */
public interface AuthTokenService {

    /**
     * 签发令牌对；{@code tokenVersionHint} 非空时跳过 Redis 版本读取（须与 {@code userId} 一致，例如表单登录已预取）。
     */
    default AuthTokenPair issueTokens(String userId, String deviceId, String clientIp) {
        return issueTokens(userId, deviceId, clientIp, null);
    }

    AuthTokenPair issueTokens(String userId, String deviceId, String clientIp, Long tokenVersionHint);

    /**
     * 使用刷新令牌换取新的令牌对，并可选地撤销旧的刷新令牌
     *
     * @param refreshToken 刷新令牌
     * @param clientIp     客户端 IP
     * @param deviceId     设备 ID
     * @return 新的令牌对
     */
    AuthTokenPair refreshTokens(String refreshToken, String clientIp, String deviceId);

    boolean isAccessTokenValid(String accessToken);

    /**
     * 撤销指定的令牌（将其加入黑名单并从缓存移除）
     *
     * @param accessToken  待撤销的访问令牌
     * @param refreshToken 待撤销的刷新令牌
     */
    void revokeTokens(String accessToken, String refreshToken);

    /**
     * Authorization 请求头优先，其次 accessToken 参数
     */
    Optional<String> resolveAccessToken(HttpServletRequest request);

    /**
     * X-Refresh-Token 优先，其次 refreshToken 参数
     */
    Optional<String> resolveRefreshToken(HttpServletRequest request);
}

