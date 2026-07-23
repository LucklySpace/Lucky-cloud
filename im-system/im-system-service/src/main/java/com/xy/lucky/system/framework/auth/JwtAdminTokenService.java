package com.xy.lucky.system.framework.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

@Service
public class JwtAdminTokenService {

    private static final String INSECURE_DEFAULT_SECRET =
            "lucky-im-system-jwt-secret-change-in-production-32bytes";

    private final byte[] secret;

    public JwtAdminTokenService(@Value("${lucky.im.system.security.jwt-secret:${JWT_SECRET:}}") String secret,
                                Environment environment) {
        // Nacos stores the `${JWT_SECRET:}` expression as-is when the environment
        // variable is absent. Treat that unresolved placeholder as missing rather
        // than validating the placeholder text as the actual signing key.
        secret = normalizeSecret(secret);
        if (secret == null || secret.isBlank()) {
            if (Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
                throw new IllegalStateException("lucky.im.system.security.jwt-secret must be configured in prod");
            }
            byte[] randomSecret = new byte[32];
            new SecureRandom().nextBytes(randomSecret);
            secret = Base64.getUrlEncoder().withoutPadding().encodeToString(randomSecret);
            // 本地未配置密钥时使用进程级随机值；重启后旧后台会话失效，但不会暴露固定密钥。
            org.slf4j.LoggerFactory.getLogger(JwtAdminTokenService.class)
                    .warn("未配置管理员 JWT 密钥，当前非 prod 环境使用临时随机密钥；请配置 JWT_SECRET");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32
                || INSECURE_DEFAULT_SECRET.equals(secret)) {
            throw new IllegalStateException("lucky.im.system.security.jwt-secret must be a non-default secret of at least 32 bytes");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    private String normalizeSecret(String configuredSecret) {
        if (configuredSecret == null) {
            return null;
        }
        String value = configuredSecret.trim();
        if (value.isEmpty()
                || (value.startsWith("${") && value.endsWith("}"))
                // Older Nacos snapshots may still contain the removed default.
                || INSECURE_DEFAULT_SECRET.equals(value)) {
            return null;
        }
        return value;
    }

    public AdminSecurityContext.AdminPrincipal parse(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new SecurityException("缺少 Authorization Bearer token");
        }
        String token = authorization.substring("Bearer ".length()).trim();
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            JWSVerifier verifier = new MACVerifier(secret);
            if (!jwt.verify(verifier)) {
                throw new SecurityException("JWT 签名无效");
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expiresAt = claims.getExpirationTime();
            if (expiresAt != null && expiresAt.before(new Date())) {
                throw new SecurityException("JWT 已过期");
            }
            Long userId = Long.parseLong(claims.getSubject());
            Integer tokenVersion = integerClaim(claims, "tv");
            return new AdminSecurityContext.AdminPrincipal(userId, tokenVersion == null ? 0 : tokenVersion);
        } catch (ParseException e) {
            throw new SecurityException("JWT 格式错误", e);
        } catch (Exception e) {
            if (e instanceof SecurityException securityException) {
                throw securityException;
            }
            throw new SecurityException("JWT 解析失败", e);
        }
    }

    public String issue(Long userId, Integer tokenVersion) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(userId))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofHours(12))))
                .claim("tv", tokenVersion == null ? 0 : tokenVersion)
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("JWT 签发失败", e);
        }
    }

    private Integer integerClaim(JWTClaimsSet claims, String name) {
        Object value = claims.getClaim(name);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }
}
