package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.api.dto.oauth.OAuth2AuthorizeDto;
import com.xy.lucky.auth.api.dto.oauth.OAuth2TokenDto;
import com.xy.lucky.auth.api.vo.oauth.OAuth2AuthorizeVo;
import com.xy.lucky.auth.api.vo.oauth.OAuth2TokenVo;
import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import com.xy.lucky.auth.domain.dto.OAuth2AuthorizationCode;
import com.xy.lucky.auth.domain.mapper.AuthTokenMapper;
import com.xy.lucky.auth.domain.mapper.OAuth2AuthorizeMapper;
import com.xy.lucky.auth.security.config.OAuth2Properties;
import com.xy.lucky.auth.security.helper.PkceUtils;
import com.xy.lucky.auth.service.AuthTokenService;
import com.xy.lucky.auth.service.OAuth2Service;
import com.xy.lucky.auth.service.RateLimitService;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.auth.utils.RequestContextUtil;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * OAuth2.1 授权服务实现
 *
 * <p>实现授权码流程（Authorization Code Flow）并强制要求 PKCE，
 * 防止授权码拦截攻击（Authorization Code Interception Attack）。
 *
 * <p>流程：
 * <ol>
 *   <li>{@link #authorize} - 验证客户端 → 校验 PKCE → 生成一次性授权码</li>
 *   <li>{@link #token}     - 校验授权码 → 验证 PKCE verifier → 签发令牌对</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuth2ServiceImpl implements OAuth2Service {

    private static final String AUTH_CODE_KEY_PREFIX = "im:auth:oauth2:code:";
    private static final String RATE_LIMIT_AUTHORIZE_IP_PREFIX = "im:auth:rate_limit:oauth2:authorize:ip:";
    private static final String RATE_LIMIT_AUTHORIZE_CLIENT_PREFIX = "im:auth:rate_limit:oauth2:authorize:client:";
    private static final String RATE_LIMIT_TOKEN_IP_PREFIX = "im:auth:rate_limit:oauth2:token:ip:";
    private static final String RATE_LIMIT_TOKEN_CLIENT_PREFIX = "im:auth:rate_limit:oauth2:token:client:";

    private static final int RATE_LIMIT_MAX = 10;
    private static final long RATE_LIMIT_WINDOW_SECONDS = TimeUnit.MINUTES.toSeconds(5);

    private final OAuth2Properties oAuth2Properties;
    private final RedisCache redisCache;
    private final AuthTokenService authTokenService;
    private final RateLimitService rateLimitService;
    private final AuthTokenMapper authTokenMapper;
    private final OAuth2AuthorizeMapper oauth2AuthorizeMapper;

    /**
     * 授权端点：生成一次性授权码
     *
     * <p>用户必须携带有效 AccessToken（已登录），校验通过后签发授权码存入 Redis。
     * 如客户端配置要求 PKCE，则强制校验 {@code code_challenge} 参数。
     *
     * @param request           HTTP 请求（用于提取 Token 和限流信息）
     * @param authorizeRequest  授权参数（查询串绑定，见 {@link OAuth2AuthorizeDto}）
     * @return 包含授权码和过期时间的结果
     */
    @Override
    public OAuth2AuthorizeVo authorize(HttpServletRequest request, OAuth2AuthorizeDto authorizeRequest) {
        String responseType = authorizeRequest.responseType();
        String clientId = authorizeRequest.clientId();
        String redirectUri = authorizeRequest.redirectUri();
        String codeChallenge = authorizeRequest.codeChallenge();
        String codeChallengeMethod = authorizeRequest.codeChallengeMethod();
        String state = authorizeRequest.state();
        String scope = authorizeRequest.scope();
        if (!"code".equalsIgnoreCase(responseType)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_UNSUPPORTED_RESPONSE_TYPE);
        }

        OAuth2Properties.Client client = resolveClient(clientId);
        validateRedirectUri(client, redirectUri);
        validateScope(client, scope);
        enforceRateLimit(
                RequestContextUtil.resolveClientIp(request), clientId,
                RATE_LIMIT_AUTHORIZE_IP_PREFIX, RATE_LIMIT_AUTHORIZE_CLIENT_PREFIX
        );

        boolean requirePkce = oAuth2Properties.isPkceRequired() || client.isRequirePkce();
        if (requirePkce) {
            validatePkceChallenge(codeChallenge, codeChallengeMethod);
        }

        String accessToken = authTokenService.resolveAccessToken(request).orElse(null);
        if (!StringUtils.hasText(accessToken) || !authTokenService.isAccessTokenValid(accessToken)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_ACCESS_TOKEN_INVALID);
        }

        String userId = JwtUtil.getUsername(accessToken);
        if (!StringUtils.hasText(userId)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_ACCESS_TOKEN_INVALID);
        }

        String code = UUID.randomUUID().toString().replace("-", "");
        long issuedAt = System.currentTimeMillis();
        long expiresAt = issuedAt + TimeUnit.SECONDS.toMillis(oAuth2Properties.getAuthorizationCodeTtlSeconds());

        OAuth2AuthorizationCode record = new OAuth2AuthorizationCode()
                .setCode(code)
                .setClientId(clientId)
                .setUserId(userId)
                .setRedirectUri(redirectUri)
                .setCodeChallenge(codeChallenge)
                .setCodeChallengeMethod(codeChallengeMethod)
                .setScopes(parseScope(scope))
                .setIssuedAt(issuedAt)
                .setExpiresAt(expiresAt);

        redisCache.set(AUTH_CODE_KEY_PREFIX + code, record,
                oAuth2Properties.getAuthorizationCodeTtlSeconds(), TimeUnit.SECONDS);

        log.info("OAuth2 授权码已签发: clientId={}, userId={}", clientId, userId);
        return oauth2AuthorizeMapper.toAuthorizeVo(code, state, redirectUri, oAuth2Properties.getAuthorizationCodeTtlSeconds());
    }

    /**
     * 令牌端点：用授权码换取访问令牌
     *
     * <p><b>消费语义：</b>授权码通过 {@link RedisCache#take(String)} 与后续校验在同一个请求内顺序执行，
     * 先原子取出以防并发重放；若 redirect/PKCE 等校验失败则码已核销，客户端需重新走授权页（更安全）。
     *
     * @param request      HTTP 请求（用于提取设备信息和限流）
     * @param tokenRequest 令牌请求参数（表单绑定，见 {@link OAuth2TokenDto}）
     * @return 包含 AccessToken、RefreshToken 的令牌结果
     */
    @Override
    public OAuth2TokenVo token(HttpServletRequest request, OAuth2TokenDto tokenRequest) {
        String grantType = tokenRequest.grantType();
        String code = tokenRequest.code();
        String redirectUri = tokenRequest.redirectUri();
        String codeVerifier = tokenRequest.codeVerifier();
        String clientId = tokenRequest.clientId();
        if (!"authorization_code".equalsIgnoreCase(grantType)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_UNSUPPORTED_GRANT_TYPE);
        }

        if (!StringUtils.hasText(code)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_REQUEST);
        }

        String clientIp = RequestContextUtil.resolveClientIp(request);
        enforceRateLimit(clientIp, clientId,
                RATE_LIMIT_TOKEN_IP_PREFIX, RATE_LIMIT_TOKEN_CLIENT_PREFIX);

        OAuth2AuthorizationCode record = redisCache.take(AUTH_CODE_KEY_PREFIX + code);
        if (record == null) {
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }

        long now = System.currentTimeMillis();
        if (now > record.getExpiresAt()) {
            log.warn("OAuth2 授权码已过期: clientId={}", clientId);
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }

        OAuth2Properties.Client client = resolveClient(clientId);
        validateRedirectUri(client, redirectUri);

        if (!clientId.equals(record.getClientId()) || !redirectUri.equals(record.getRedirectUri())) {
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }

        boolean requirePkce = oAuth2Properties.isPkceRequired() || client.isRequirePkce();
        if (requirePkce) {
            validatePkceVerifier(codeVerifier);
            if (!PkceUtils.verifyChallenge(codeVerifier, record.getCodeChallenge(), record.getCodeChallengeMethod())) {
                log.warn("PKCE 校验失败: clientId={}", clientId);
                throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
            }
        }

        String deviceId = RequestContextUtil.resolveDeviceId(request, clientIp);
        AuthTokenPair pair = authTokenService.issueTokens(record.getUserId(), deviceId, clientIp);

        log.info("OAuth2 令牌换取成功: clientId={}, userId={}", clientId, record.getUserId());
        return authTokenMapper.toOAuth2TokenVo(pair, record.getScopes());
    }

    // ==================== 限流 ====================

    /**
     * 对 IP 与 Client 两个维度做固定窗口计数限流（与登录限流语义一致，由 {@link RateLimitService} 实现）。
     *
     * @param clientIp        客户端 IP
     * @param clientId        客户端标识
     * @param ipKeyPrefix     IP 维度限流 Key 前缀
     * @param clientKeyPrefix Client 维度限流 Key 前缀
     */
    private void enforceRateLimit(String clientIp, String clientId,
                                  String ipKeyPrefix, String clientKeyPrefix) {
        rateLimitService.enforceDualKeyFixedWindow(
                ipKeyPrefix + Optional.ofNullable(clientIp).orElse(""),
                clientKeyPrefix + Optional.ofNullable(clientId).orElse(""),
                RATE_LIMIT_MAX,
                Duration.ofSeconds(RATE_LIMIT_WINDOW_SECONDS));
    }

    // ==================== 参数校验 ====================

    private OAuth2Properties.Client resolveClient(String clientId) {
        if (!StringUtils.hasText(clientId)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_REQUEST);
        }
        return oAuth2Properties.getClients().stream()
                .filter(c -> clientId.equals(c.getClientId()))
                .findFirst()
                .orElseThrow(() -> new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_CLIENT));
    }

    private void validateRedirectUri(OAuth2Properties.Client client, String redirectUri) {
        if (!StringUtils.hasText(redirectUri) || client.getRedirectUris() == null) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_REQUEST);
        }
        if (client.getRedirectUris().stream().noneMatch(uri -> uri.equalsIgnoreCase(redirectUri))) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_REDIRECT_URI_MISMATCH);
        }
    }

    private void validateScope(OAuth2Properties.Client client, String scope) {
        List<String> requested = parseScope(scope);
        if (requested.isEmpty()) {
            return;
        }
        List<String> allowed = Optional.ofNullable(client.getScopes()).orElse(List.of());
        if (!allowed.containsAll(requested)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_SCOPE);
        }
    }

    /**
     * 校验 PKCE code_challenge 参数合法性（仅在 authorize 阶段调用）
     */
    private void validatePkceChallenge(String codeChallenge, String codeChallengeMethod) {
        if (!StringUtils.hasText(codeChallenge) || !StringUtils.hasText(codeChallengeMethod)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_PKCE);
        }
        if (!"S256".equalsIgnoreCase(codeChallengeMethod)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_PKCE);
        }
        int len = codeChallenge.length();
        if (len < 43 || len > 128) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_PKCE);
        }
    }

    /**
     * 校验 PKCE code_verifier 参数合法性（仅在 token 阶段调用）
     */
    private void validatePkceVerifier(String codeVerifier) {
        if (!StringUtils.hasText(codeVerifier)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_PKCE);
        }
        int len = codeVerifier.length();
        if (len < 43 || len > 128) {
            throw new AuthenticationFailException(ResultCode.AUTH_OAUTH_INVALID_PKCE);
        }
    }

    private List<String> parseScope(String scope) {
        if (!StringUtils.hasText(scope)) {
            return List.of();
        }
        return Arrays.stream(scope.split("[ ,]+"))
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());
    }
}
