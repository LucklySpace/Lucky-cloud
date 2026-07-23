package com.xy.lucky.core.utils;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import lombok.extern.slf4j.Slf4j;

import java.text.ParseException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * JWT 工具类
 */
@Slf4j
public final class JwtUtil {

    /**
     * HMAC 密钥必须 >= 32 字节。生产环境建议通过 JVM 参数 {@code -Dim.jwt.secret=...}
     * 或环境变量 {@code IM_JWT_SECRET} 注入；默认值仅用于本地开发与兼容旧部署。
     */
    private static final String DEFAULT_SECRET_KEY = "YourVerySecureSuperLongSecretKeyAtLeast32Byte!";
    private static final byte[] SECRET = resolveSecret().getBytes(StandardCharsets.UTF_8);

    // 标准字段
    private static final String ISSUED_AT = "iat";
    private static final String EXPIRES_AT = "exp";
    private static final String NOT_BEFORE = "nbf";
    private static final String JWT_ID = "jti";
    private static final String TOKEN_USE = "token_use";
    public static final String TOKEN_USE_ACCESS = "access";
    public static final String TOKEN_USE_REFRESH = "refresh";

    // 签名器
    private static final JWSSigner SIGNER;
    static {
        try {
            SIGNER = new MACSigner(SECRET);
        } catch (KeyLengthException e) {
            throw new IllegalStateException("JWT 签名器初始化失败: 密钥长度不足", e);
        }
    }

    private JwtUtil() {
    }

    /**
     * 创建 Token
     */
    public static String createToken(String username, long version,
                                     long amount, ChronoUnit unit) {
        return createAccessToken(username, version, amount, unit);
    }

    public static String createAccessToken(String username, long version,
                                           long amount, ChronoUnit unit) {
        return createTypedToken(username, version, amount, unit, TOKEN_USE_ACCESS);
    }

    public static String createRefreshToken(String username, long version,
                                            long amount, ChronoUnit unit) {
        return createTypedToken(username, version, amount, unit, TOKEN_USE_REFRESH);
    }

    private static String createTypedToken(String username, long version,
                                           long amount, ChronoUnit unit, String tokenUse) {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(unit, "unit");
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        try {
            Instant now = Instant.now(); // UTC
            Instant exp = now.plus(amount, unit);

            Map<String, Object> payload = new HashMap<>();
            payload.put(ISSUED_AT, now.getEpochSecond());
            payload.put(NOT_BEFORE, now.getEpochSecond());
            payload.put(EXPIRES_AT, exp.getEpochSecond());
            payload.put(JWT_ID, UUID.randomUUID().toString());
            payload.put("username", username);
            payload.put("ver", version);
            payload.put(TOKEN_USE, tokenUse);

            JWSObject jws = new JWSObject(
                    new JWSHeader(JWSAlgorithm.HS256),
                    new Payload(payload)
            );
            jws.sign(SIGNER);
            return jws.serialize();
        } catch (Exception e) {
            log.error("createToken error:", e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 刷新 Token
     */
    public static String refreshToken(String token, long amount, ChronoUnit unit) {
        Objects.requireNonNull(unit, "unit");
        if (!validate(token)) {
            throw new IllegalArgumentException("token is invalid or expired");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        try {
            Map<String, Object> old = getPayload(token).toJSONObject();
            old.remove(ISSUED_AT);
            old.remove(NOT_BEFORE);
            old.remove(EXPIRES_AT);
            old.remove(JWT_ID);

            Instant now = Instant.now();
            Instant exp = now.plus(amount, unit);

            old.put(ISSUED_AT, now.getEpochSecond());
            old.put(NOT_BEFORE, now.getEpochSecond());
            old.put(EXPIRES_AT, exp.getEpochSecond());
            old.put(JWT_ID, UUID.randomUUID().toString());

            JWSObject jws = new JWSObject(
                    new JWSHeader(JWSAlgorithm.HS256),
                    new Payload(old)
            );
            jws.sign(SIGNER);
            return jws.serialize();
        } catch (Exception e) {
            log.error("refreshToken error:", e);
            throw new RuntimeException(e);
        }
    }

    /** 验证是否有效 */
    public static boolean validate(String token) {
        try {
            if (token == null || token.isBlank()) return false;

            JWSObject jwsObject = JWSObject.parse(token);
            if (!jwsObject.verify(new MACVerifier(SECRET))) {
                return false;
            }

            Instant now = Instant.now();
            Map<String, Object> claims = jwsObject.getPayload().toJSONObject();
            Long nbfClaim = toLongClaim(claims.get(NOT_BEFORE));
            Long expClaim = toLongClaim(claims.get(EXPIRES_AT));
            if (nbfClaim == null || expClaim == null) {
                return false;
            }
            Instant nbf = Instant.ofEpochSecond(nbfClaim);
            Instant exp = Instant.ofEpochSecond(expClaim);

            return !now.isBefore(nbf) && now.isBefore(exp);
        } catch (Exception e) {
            log.debug("validate token error: {}", e.getMessage());
            return false;
        }
    }

    public static boolean validateAccessToken(String token) {
        return validate(token) && TOKEN_USE_ACCESS.equals(getTokenUse(token));
    }

    public static boolean validateRefreshToken(String token) {
        return validate(token) && TOKEN_USE_REFRESH.equals(getTokenUse(token));
    }

    public static String getTokenUse(String token) {
        try {
            Object value = getPayload(token).toJSONObject().get(TOKEN_USE);
            return value == null ? null : value.toString();
        } catch (Exception e) {
            log.debug("getTokenUse token parse error: {}", e.getMessage());
            return null;
        }
    }

    public static String getUsername(String token) {
        try {
            Object username = getPayload(token).toJSONObject().get("username");
            return username == null ? null : username.toString();
        } catch (ParseException e) {
            log.debug("getUsername token parse error: {}", e.getMessage());
            return null;
        }
    }

    public static long getTokenVersion(String token) {
        try {
            Object ver = getPayload(token).toJSONObject().get("ver");
            return ver == null ? 0L : Long.parseLong(ver.toString());
        } catch (Exception e) {
            log.debug("getTokenVersion token parse error: {}", e.getMessage());
            return 0L;
        }
    }

    public static Date getIssuedAt(String token) throws ParseException {
        Long ts = toLongClaim(getPayload(token).toJSONObject().get(ISSUED_AT));
        return ts == null ? null : Date.from(Instant.ofEpochSecond(ts));
    }

    public static Date getNotBefore(String token) throws ParseException {
        Long ts = toLongClaim(getPayload(token).toJSONObject().get(NOT_BEFORE));
        return ts == null ? null : Date.from(Instant.ofEpochSecond(ts));
    }

    public static Date getExpiresAt(String token) throws ParseException {
        Long ts = toLongClaim(getPayload(token).toJSONObject().get(EXPIRES_AT));
        return ts == null ? null : Date.from(Instant.ofEpochSecond(ts));
    }

    private static Payload getPayload(String token) throws ParseException {
        return JWSObject.parse(token).getPayload();
    }

    private static String resolveSecret() {
        String fromProperty = System.getProperty("im.jwt.secret");
        if (fromProperty != null && !fromProperty.isBlank()) {
            return fromProperty;
        }
        String fromEnv = System.getenv("IM_JWT_SECRET");
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return DEFAULT_SECRET_KEY;
    }

    /**
     * 是否仍在使用内置默认签名密钥（既未配 {@code -Dim.jwt.secret} 也未配 {@code IM_JWT_SECRET}）。
     * <p>默认密钥是仓库里的公开常量——生产用它等于签名密钥人人可见、可伪造任意用户令牌。
     * 生产启动应据此 fail-fast（见 im-auth 的 JwtSecretGuard）。
     */
    public static boolean isUsingDefaultSecret() {
        return DEFAULT_SECRET_KEY.equals(resolveSecret());
    }

    private static Long toLongClaim(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }

    /**
     * 获取剩余过期时间（毫秒）
     */
    public static long getRemainingMillis(String token) {
        try {
            long exp = getExpiresAt(token).getTime();
            long now = Instant.now().toEpochMilli();
            return Math.max(exp - now, 0);
        } catch (Exception e) {
            log.error("getRemainingMillis error:", e);
            return 0;
        }
    }

    public static long getRemaining(String token, TimeUnit unit) {
        long ms = getRemainingMillis(token);
        return unit.convert(ms, TimeUnit.MILLISECONDS);
    }
}
