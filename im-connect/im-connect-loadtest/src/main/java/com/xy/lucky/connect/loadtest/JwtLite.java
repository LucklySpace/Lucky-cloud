package com.xy.lucky.connect.loadtest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;

/**
 * 压测用 HS256 JWT 生成器（零第三方依赖）。
 *
 * <p>与 im-starter-core 的 {@code JwtUtil} 保持 wire 兼容：
 * <ul>
 *   <li>alg=HS256，header 仅 {@code alg/typ}；</li>
 *   <li>payload 字段：iat / nbf / exp / jti / username / ver / token_use=access；</li>
 *   <li>签名密钥：{@code -Dim.jwt.secret} → {@code IM_JWT_SECRET} 环境变量 → 仓库默认值
 *       （与 JwtUtil.resolveSecret 完全一致，保证压测 token 能通过服务端鉴权）。</li>
 * </ul>
 */
public final class JwtLite {

    private static final String DEFAULT_SECRET_KEY = "YourVerySecureSuperLongSecretKeyAtLeast32Byte!";
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private JwtLite() {
    }

    public static String createAccessToken(String username, long version, long ttlSeconds) {
        long now = System.currentTimeMillis() / 1000L;
        String header = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
        String payload = "{\"iat\":" + now
                + ",\"nbf\":" + now
                + ",\"exp\":" + (now + ttlSeconds)
                + ",\"jti\":\"" + UUID.randomUUID() + "\""
                + ",\"username\":\"" + username + "\""
                + ",\"ver\":" + version
                + ",\"token_use\":\"access\"}";

        String signingInput = B64.encodeToString(header.getBytes(StandardCharsets.UTF_8))
                + "." + B64.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = B64.encodeToString(hmacSha256(secret(), signingInput));
        return signingInput + "." + signature;
    }

    private static byte[] hmacSha256(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 不可用", e);
        }
    }

    private static String secret() {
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

    /** 仅用于冒烟自检：验证签名（与服务端同一套逻辑，确认 token 合法）。 */
    public static boolean verify(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return false;
            }
            byte[] expect = hmacSha256(secret(), parts[0] + "." + parts[1]);
            return MessageDigest.isEqual(expect, Base64.getUrlDecoder().decode(parts[2]));
        } catch (Exception e) {
            return false;
        }
    }
}
