package com.xy.lucky.auth.security.helper;

import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * PKCE（Proof Key for Code Exchange）工具类
 *
 * <p>实现 RFC 7636 定义的 S256 方法：
 * <pre>
 *   code_challenge = BASE64URL(SHA256(ASCII(code_verifier)))
 * </pre>
 *
 * <p>用于 OAuth2.1 授权码流程，防止授权码拦截攻击。
 */
@UtilityClass
public class PkceUtils {

    /**
     * 根据 code_verifier 生成 S256 code_challenge
     *
     * @param codeVerifier 原始随机字符串（43-128 个 ASCII 字符）
     * @return Base64URL 编码（无填充）的 SHA-256 摘要
     * @throws IllegalStateException JVM 不支持 SHA-256 时抛出（理论上不会发生）
     */
    public static String generateCodeChallenge(String codeVerifier) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 缺少 SHA-256 算法支持", e);
        }
    }

    /**
     * 校验 code_verifier 是否与 code_challenge 匹配
     *
     * <p>仅支持 S256 方法；任意参数为 null 时直接返回 false。
     *
     * @param codeVerifier        客户端提供的原始随机字符串
     * @param codeChallenge       服务端存储的挑战码
     * @param codeChallengeMethod 挑战方法，必须为 {@code S256}（大小写不敏感）
     * @return true 表示校验通过
     */
    public static boolean verifyChallenge(String codeVerifier, String codeChallenge, String codeChallengeMethod) {
        if (codeVerifier == null || codeChallenge == null || codeChallengeMethod == null) {
            return false;
        }
        if (!"S256".equalsIgnoreCase(codeChallengeMethod)) {
            return false;
        }
        return generateCodeChallenge(codeVerifier).equals(codeChallenge);
    }
}
