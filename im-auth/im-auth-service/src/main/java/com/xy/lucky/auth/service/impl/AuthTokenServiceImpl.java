package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import com.xy.lucky.auth.service.AuthTokenService;
import com.xy.lucky.auth.service.TokenVersionService;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.domain.po.ImAuthTokenPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.database.auth.ImAuthTokenDubboService;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import com.xy.lucky.security.SecurityAuthProperties;
import com.xy.lucky.security.exception.AuthenticationFailException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class AuthTokenServiceImpl implements AuthTokenService {

    private static final String USER_TOKEN_META_KEY = "im:auth:token:meta:";
    private static final String BLACKLIST_KEY = "im:auth:token:blacklist:";
    private static final String REFRESH_TOKEN_HEADER = "X-Refresh-Token";
    private static final int DEFAULT_ACCESS_TTL_MINUTES = 30;
    private static final int DEFAULT_REFRESH_TTL_HOURS = 720;

    private final RedisCache redisCache;
    private final SecurityAuthProperties authProperties;
    private final TokenVersionService tokenVersionService;
    private final TaskExecutor taskExecutor;


    @DubboReference
    private ImBizIdDubboService bizIdService;

    public AuthTokenServiceImpl(RedisCache redisCache,
                                SecurityAuthProperties authProperties,
                                TokenVersionService tokenVersionService,
                                @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.redisCache = redisCache;
        this.authProperties = authProperties;
        this.tokenVersionService = tokenVersionService;
        this.taskExecutor = taskExecutor;
    }

    @DubboReference
    private ImAuthTokenDubboService authTokenDubboService;

    @Override
    public AuthTokenPair issueTokens(String userId, String deviceId, String clientIp, Long tokenVersionHint) {
        return createTokenPair(requireUserId(userId), normalizeDeviceId(deviceId), clientIp, tokenVersionHint);
    }

    private AuthTokenPair createTokenPair(String userId, String deviceId, String clientIp, Long tokenVersionHint) {
        Long persistentUserId = parseRequiredLongId(userId, "userId");
        Long persistentDeviceId = parseOptionalLongId(deviceId);
        int accessTtlMinutes = getAccessTtlMinutes();
        int refreshTtlHours = getRefreshTtlHours();
        long accessExpiresIn = TimeUnit.MINUTES.toSeconds(accessTtlMinutes);
        long refreshExpiresIn = TimeUnit.HOURS.toSeconds(refreshTtlHours);
        long tokenVersion = tokenVersionHint != null
                ? tokenVersionHint
                : tokenVersionService.getCurrentVersion(userId);
        long now = System.currentTimeMillis();

        CompletableFuture<String> accessFut = CompletableFuture.supplyAsync(
                () -> JwtUtil.createToken(userId, tokenVersion, accessTtlMinutes, ChronoUnit.MINUTES),
                taskExecutor);
        CompletableFuture<String> refreshFut = CompletableFuture.supplyAsync(
                () -> JwtUtil.createToken(userId, tokenVersion, refreshTtlHours, ChronoUnit.HOURS),
                taskExecutor);
        String accessToken;
        String refreshToken;
        try {
            accessToken = accessFut.join();
            refreshToken = refreshFut.join();
        } catch (CompletionException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            log.error("JWT 签发失败: {}", cause.getMessage(), cause);
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_SIGN_FAILED);
        }

        TokenMeta tokenMeta = new TokenMeta(
                accessToken,
                refreshToken,
                deviceId,
                tokenVersion,
                now,
                now + TimeUnit.SECONDS.toMillis(accessExpiresIn),
                now + TimeUnit.SECONDS.toMillis(refreshExpiresIn)
        );
        cacheUserTokenMeta(userId, tokenMeta, refreshExpiresIn);
        persistTokenRecordAsync(persistentUserId, persistentDeviceId, clientIp, tokenVersion,
                now, accessExpiresIn, refreshExpiresIn, accessToken, refreshToken);

        if (log.isDebugEnabled()) {
            log.debug("令牌签发成功：userId={}, deviceId={}, version={}, ip={}",
                    userId, deviceId, tokenVersion, clientIp);
        }

        return new AuthTokenPair()
                .setUserId(userId)
                .setAccessToken(accessToken)
                .setRefreshToken(refreshToken)
                .setAccessExpiresIn(accessExpiresIn)
                .setRefreshExpiresIn(refreshExpiresIn);
    }

    @Override
    public AuthTokenPair refreshTokens(String refreshToken, String clientIp, String deviceId) {
        if (!StringUtils.hasText(refreshToken)) {
            log.warn("刷新令牌为空");
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_NULL);
        }

        if (isTokenBlacklisted(refreshToken)) {
            log.warn("刷新令牌已被撤销：{}", maskToken(refreshToken));
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }

        if (!JwtUtil.validate(refreshToken)) {
            log.warn("刷新令牌不存在或已过期：{}", maskToken(refreshToken));
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_EXPIRED);
        }

        String userId = requireUserId(JwtUtil.getUsername(refreshToken));
        long tokenVersion = JwtUtil.getTokenVersion(refreshToken);
        if (!tokenVersionService.isVersionValid(userId, tokenVersion)) {
            log.warn("令牌版本已失效：userId={}, tokenVersion={}", userId, tokenVersion);
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_VERSION_INVALID);
        }

        TokenMeta tokenMeta = readTokenMeta(userId);
        if (tokenMeta == null) {
            log.warn("刷新令牌不存在或已过期：{}", maskToken(refreshToken));
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_EXPIRED);
        }

        if (!refreshToken.equals(tokenMeta.refreshToken())) {
            log.warn("刷新令牌不匹配：{}", maskToken(refreshToken));
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }

        String normalizedDeviceId = normalizeDeviceId(deviceId);
        String storedDeviceId = tokenMeta.deviceId();
        String boundDeviceId = StringUtils.hasText(normalizedDeviceId) ? normalizedDeviceId : storedDeviceId;
        if (StringUtils.hasText(storedDeviceId)
                && StringUtils.hasText(normalizedDeviceId)
                && !storedDeviceId.equals(normalizedDeviceId)) {
            log.warn("设备绑定校验失败：storedDevice={}, requestDevice={}",
                    storedDeviceId, normalizedDeviceId);
            throw new AuthenticationFailException(ResultCode.AUTH_DEVICE_MISMATCH);
        }

        boolean reuseRefreshToken = Boolean.TRUE.equals(authProperties.getReuseRefreshTokens());
        if (reuseRefreshToken) {
            int accessTtlMinutes = getAccessTtlMinutes();
            long accessExpiresIn = TimeUnit.MINUTES.toSeconds(accessTtlMinutes);
            long refreshExpiresIn = JwtUtil.getRemaining(refreshToken, TimeUnit.SECONDS);
            if (refreshExpiresIn <= 0) {
                log.warn("刷新令牌不存在或已过期：{}", maskToken(refreshToken));
                throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_EXPIRED);
            }

            long now = System.currentTimeMillis();
            String accessToken = JwtUtil.createToken(userId, tokenVersion, accessTtlMinutes, ChronoUnit.MINUTES);
            TokenMeta refreshedMeta = new TokenMeta(
                    accessToken,
                    refreshToken,
                    boundDeviceId,
                    tokenVersion,
                    now,
                    now + TimeUnit.SECONDS.toMillis(accessExpiresIn),
                    now + TimeUnit.SECONDS.toMillis(refreshExpiresIn)
            );
            cacheUserTokenMeta(userId, refreshedMeta, refreshExpiresIn);
            persistTokenRecordAsync(parseRequiredLongId(userId, "userId"), parseOptionalLongId(boundDeviceId),
                    clientIp, tokenVersion, now, accessExpiresIn, refreshExpiresIn, accessToken, refreshToken);

            log.info("令牌刷新成功：userId={}", userId);

            return new AuthTokenPair()
                    .setUserId(userId)
                    .setAccessToken(accessToken)
                    .setRefreshToken(refreshToken)
                    .setAccessExpiresIn(accessExpiresIn)
                    .setRefreshExpiresIn(refreshExpiresIn);
        } else {
            AuthTokenPair newPair = createTokenPair(userId, boundDeviceId, clientIp, null);
            blacklistToken(refreshToken, getRefreshTokenTtlSeconds());
            redisCache.del(USER_TOKEN_META_KEY + userId);
            log.info("令牌刷新成功：userId={}", userId);
            return newPair;
        }
    }

    @Override
    public void revokeTokens(String accessToken, String refreshToken) {
        if (StringUtils.hasText(accessToken)) {
            revokeAccessToken(accessToken);
        }

        if (StringUtils.hasText(refreshToken)) {
            revokeRefreshToken(refreshToken);
        }
    }

    /**
     * 撤销访问令牌
     */
    private void revokeAccessToken(String accessToken) {
        blacklistToken(accessToken, getAccessTokenTtlSeconds());
        clearTokenMetaByToken(accessToken);
        log.debug("访问令牌已撤销：{}", maskToken(accessToken));
    }

    /**
     * 撤销刷新令牌
     */
    private void revokeRefreshToken(String refreshToken) {
        blacklistToken(refreshToken, getRefreshTokenTtlSeconds());
        clearTokenMetaByToken(refreshToken);
        log.debug("刷新令牌已撤销：{}", maskToken(refreshToken));
    }

    /**
     * 将令牌加入黑名单
     */
    private void blacklistToken(String token, long fallbackTtlSeconds) {
        long ttlSeconds = resolveTokenTtlSeconds(token, fallbackTtlSeconds);
        redisCache.set(BLACKLIST_KEY + token, System.currentTimeMillis(), ttlSeconds, TimeUnit.SECONDS);
    }

    /**
     * 检查令牌是否在黑名单中
     */
    private boolean isTokenBlacklisted(String token) {
        return redisCache.hasKey(BLACKLIST_KEY + token);
    }

    @Override
    public Optional<String> resolveAccessToken(HttpServletRequest request) {
        return resolveToken(request.getHeader(IMConstant.AUTH_TOKEN_HEADER),
                request.getParameter(IMConstant.ACCESS_TOKEN_PARAM));
    }

    @Override
    public Optional<String> resolveRefreshToken(HttpServletRequest request) {
        return resolveToken(request.getHeader(REFRESH_TOKEN_HEADER),
                request.getParameter(IMConstant.REFRESH_TOKEN_PARAM));
    }

    @Override
    public boolean isAccessTokenValid(String accessToken) {
        if (!StringUtils.hasText(accessToken)) {
            return false;
        }
        if (isTokenBlacklisted(accessToken)) {
            return false;
        }
        if (!JwtUtil.validate(accessToken)) {
            return false;
        }
        String userId = JwtUtil.getUsername(accessToken);
        if (!StringUtils.hasText(userId)) {
            return false;
        }
        long tokenVersion = JwtUtil.getTokenVersion(accessToken);
        return tokenVersionService.isVersionValid(userId, tokenVersion);
    }

    private Optional<String> resolveToken(String headerValue, String paramValue) {
        if (StringUtils.hasText(headerValue)) {
            return Optional.of(stripBearer(headerValue));
        }
        return Optional.ofNullable(paramValue)
                .filter(StringUtils::hasText)
                .map(this::stripBearer);
    }

    private String stripBearer(String token) {
        if (!StringUtils.hasText(token)) {
            return token;
        }
        String prefix = Optional.ofNullable(authProperties.getHeader()).orElse(IMConstant.BEARER_PREFIX);
        return token.startsWith(prefix) ? token.substring(prefix.length()).trim() : token.trim();
    }

    private void persistTokenRecordAsync(Long userId, Long deviceId, String clientIp, long tokenVersion,
                                         long issuedAt, long accessExpiresIn, long refreshExpiresIn,
                                         String accessToken, String refreshToken) {
        taskExecutor.execute(() -> {
            try {
                LocalDateTime issuedAtTime = toUtcLocalDateTime(issuedAt);
                ImAuthTokenPo tokenPo = new ImAuthTokenPo()
                        .setTokenId(bizIdService.nextAuthTokenId())
                        .setUserId(userId)
                        .setDeviceId(deviceId)
                        .setClientIp(clientIp)
                        .setAccessTokenHash(DigestUtils.sha256Hex(accessToken))
                        .setRefreshTokenHash(DigestUtils.sha256Hex(refreshToken))
                        .setTokenVersion(tokenVersion)
                        .setIssuedAt(issuedAtTime)
                        .setAccessExpiresAt(toUtcLocalDateTime(issuedAt + TimeUnit.SECONDS.toMillis(accessExpiresIn)))
                        .setAbsoluteExpiresAt(toUtcLocalDateTime(issuedAt + TimeUnit.SECONDS.toMillis(refreshExpiresIn)))
                        .setIsUsed(Boolean.FALSE);
                authTokenDubboService.create(tokenPo);
            } catch (Exception e) {
                log.warn("令牌记录失败：{}", e.getMessage());
            }
        });
    }

    private void cacheUserTokenMeta(String userId, TokenMeta tokenMeta, long refreshExpiresIn) {
        redisCache.set(USER_TOKEN_META_KEY + userId, tokenMeta.toCacheMap(), refreshExpiresIn, TimeUnit.SECONDS);
    }

    private String maskToken(String token) {
        if (!StringUtils.hasText(token) || token.length() < 8) {
            return "***";
        }
        return token.substring(0, 4) + "****" + token.substring(token.length() - 4);
    }

    private TokenMeta readTokenMeta(String userId) {
        Map<String, Object> rawMeta = redisCache.get(USER_TOKEN_META_KEY + userId);
        return TokenMeta.fromCacheMap(rawMeta);
    }

    private void clearTokenMetaByToken(String token) {
        String userId = JwtUtil.getUsername(token);
        if (StringUtils.hasText(userId)) {
            redisCache.del(USER_TOKEN_META_KEY + userId.trim());
        }
    }

    private long resolveTokenTtlSeconds(String token, long fallbackTtlSeconds) {
        long ttlSeconds = JwtUtil.getRemaining(token, TimeUnit.SECONDS);
        return ttlSeconds > 0 ? ttlSeconds : fallbackTtlSeconds;
    }

    private int getAccessTtlMinutes() {
        return Optional.ofNullable(authProperties.getExpiration()).orElse(DEFAULT_ACCESS_TTL_MINUTES);
    }

    private int getRefreshTtlHours() {
        return Optional.ofNullable(authProperties.getRefreshExpiration()).orElse(DEFAULT_REFRESH_TTL_HOURS);
    }

    private long getAccessTokenTtlSeconds() {
        return TimeUnit.MINUTES.toSeconds(getAccessTtlMinutes());
    }

    private long getRefreshTokenTtlSeconds() {
        return TimeUnit.HOURS.toSeconds(getRefreshTtlHours());
    }

    private String requireUserId(String userId) {
        String normalizedUserId = StringUtils.hasText(userId) ? userId.trim() : null;
        if (!StringUtils.hasText(normalizedUserId)) {
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }
        return normalizedUserId;
    }

    private String normalizeDeviceId(String deviceId) {
        return StringUtils.hasText(deviceId) ? deviceId.trim() : null;
    }

    private Long parseRequiredLongId(String value, String fieldName) {
        Long parsed = parseOptionalLongId(value);
        if (parsed == null) {
            throw new IllegalArgumentException(fieldName + " 必须为 Long 类型数值");
        }
        return parsed;
    }

    private Long parseOptionalLongId(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private LocalDateTime toUtcLocalDateTime(long epochMilli) {
        return LocalDateTime.ofEpochSecond(epochMilli / 1000, (int) (epochMilli % 1000) * 1_000_000, ZoneOffset.UTC);
    }

    private record TokenMeta(String accessToken, String refreshToken, String deviceId,
                             Long tokenVersion, Long issuedAt, Long accessExpiresAt,
                             Long refreshExpiresAt) implements Serializable {

        private static final String ACCESS_TOKEN = "accessToken";
        private static final String REFRESH_TOKEN = "refreshToken";
        private static final String DEVICE_ID = "deviceId";
        private static final String TOKEN_VERSION = "tokenVersion";
        private static final String ISSUED_AT = "issuedAt";
        private static final String ACCESS_EXPIRES_AT = "accessExpiresAt";
        private static final String REFRESH_EXPIRES_AT = "refreshExpiresAt";

        private static TokenMeta fromCacheMap(Map<String, Object> cacheMap) {
            if (cacheMap == null || cacheMap.isEmpty()) {
                return null;
            }
            return new TokenMeta(
                    toStringValue(cacheMap.get(ACCESS_TOKEN)),
                    toStringValue(cacheMap.get(REFRESH_TOKEN)),
                    toStringValue(cacheMap.get(DEVICE_ID)),
                    toLongValue(cacheMap.get(TOKEN_VERSION)),
                    toLongValue(cacheMap.get(ISSUED_AT)),
                    toLongValue(cacheMap.get(ACCESS_EXPIRES_AT)),
                    toLongValue(cacheMap.get(REFRESH_EXPIRES_AT))
            );
        }

        private static String toStringValue(Object value) {
            return value == null ? null : value.toString();
        }

        private static Long toLongValue(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Number number) {
                return number.longValue();
            }
            try {
                return Long.parseLong(value.toString().trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }

        private Map<String, Object> toCacheMap() {
            Map<String, Object> cacheMap = new HashMap<>();
            cacheMap.put(ACCESS_TOKEN, accessToken);
            cacheMap.put(REFRESH_TOKEN, refreshToken);
            cacheMap.put(DEVICE_ID, deviceId);
            cacheMap.put(TOKEN_VERSION, tokenVersion);
            cacheMap.put(ISSUED_AT, issuedAt);
            cacheMap.put(ACCESS_EXPIRES_AT, accessExpiresAt);
            cacheMap.put(REFRESH_EXPIRES_AT, refreshExpiresAt);
            return cacheMap;
        }
    }
}
