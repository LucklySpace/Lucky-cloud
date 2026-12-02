package com.xy.lucky.push.security;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * im-push 内静态密文的统一 AES-256-GCM 原语：密钥 = SHA-256(口令)，密文形态 {@code base64url(iv).base64url(ct)}。
 *
 * <p>推送 token（{@link PushTokenCodec}）与短信 outbox 载荷共用，避免两套口径。仅做加解密，
 * 「密钥缺失怎么办 / 前缀怎么标」这类策略留给调用方。</p>
 */
public final class AesGcmCipher {

    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private AesGcmCipher() {
    }

    public static String encrypt(String key, String plaintext) throws GeneralSecurityException {
        byte[] iv = new byte[IV_BYTES];
        SECURE_RANDOM.nextBytes(iv);
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE, key(key), new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        return base64(iv) + "." + base64(encrypted);
    }

    /**
     * @throws IllegalArgumentException 密文形态非法（缺 IV 分隔符 / 非 base64）
     * @throws GeneralSecurityException 密钥不符或密文被篡改（GCM 校验失败）
     */
    public static String decrypt(String key, String payload) throws GeneralSecurityException {
        String[] parts = payload.split("\\.", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("密文缺少 IV 分隔符");
        }
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, key(key),
                new GCMParameterSpec(GCM_TAG_BITS, Base64.getUrlDecoder().decode(parts[0])));
        byte[] decrypted = cipher.doFinal(Base64.getUrlDecoder().decode(parts[1]));
        return new String(decrypted, StandardCharsets.UTF_8);
    }

    private static SecretKeySpec key(String configured) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(configured.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }

    private static String base64(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
