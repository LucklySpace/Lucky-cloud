package com.xy.lucky.push.security;

import com.xy.lucky.push.config.PushProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import jakarta.annotation.PostConstruct;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Slf4j
@Component
@RequiredArgsConstructor
public class PushTokenCodec {

    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final PushProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 启动即校验密钥——**不再有硬编码兜底密钥**。
     *
     * <p>此前密钥缺省是一个写死在仓库里的字符串、且加密默认开启：开箱即用地"加密"，
     * 用的却是人人可见的密钥。这比不加密更糟——库里存的是密文的样子，给人虚假的安全感，
     * 而任何拿到代码的人都能解开全部推送 token。原来只打一条 warn，拦不住任何人。</p>
     *
     * <p>只在推送真正启用时拦：{@code lucky.im.push.enabled} 默认 false，本地开发不受影响；
     * 一旦要发推送就必须显式给密钥。对齐 im-auth 的 {@code ${IM_AUTH_JWT_SECRET:}} 惯例
     * ——密钥一律空缺省、由环境变量注入。</p>
     */
    @PostConstruct
    void validateKey() {
        if (properties.isEnabled()
                && properties.isTokenCryptoEnabled()
                && !StringUtils.hasText(properties.getTokenCryptoKey())) {
            throw new IllegalStateException(
                    "推送已启用且开启了 token 加密，但未配置密钥："
                            + "请设置 lucky.im.push.token-crypto-key（环境变量 IM_PUSH_TOKEN_CRYPTO_KEY）；"
                            + "如确实不需要加密存储，请显式关闭 lucky.im.push.token-crypto-enabled");
        }
    }

    public String encode(String token) {
        if (!StringUtils.hasText(token) || !properties.isTokenCryptoEnabled()) {
            return token;
        }
        String prefix = properties.getTokenCryptoPrefix();
        if (token.startsWith(prefix)) {
            return token;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
            return prefix + base64(iv) + "." + base64(encrypted);
        } catch (Exception e) {
            throw new IllegalStateException("encrypt push token failed", e);
        }
    }

    /**
     * 解出可用的 token；**解不出就返回 null**（＝这个 token 不可用），绝不返回半成品。
     *
     * <p>返回垃圾比返回 null 危险得多：垃圾会被当作设备 token 发给厂商，厂商报错后可能被
     * {@link com.xy.lucky.push.provider.InvalidTokenClassifier} 判成 token 失效，
     * 进而把用户设备**永久禁用**。</p>
     *
     * <p>注意这里<b>不看</b> {@code tokenCryptoEnabled}：那个开关管的是「以后怎么写」，
     * 不是「怎么读已经写下的东西」。带前缀就说明它是密文，必须解——否则有人一关开关，
     * 库里所有密文就会被原样当 token 发出去。</p>
     */
    public String decode(String token) {
        if (!StringUtils.hasText(token)) {
            return token;
        }
        String prefix = properties.getTokenCryptoPrefix();
        if (!token.startsWith(prefix)) {
            // 明文：开启加密之前入库的存量 token，原样可用
            return token;
        }
        String raw = token.substring(prefix.length());
        String[] parts = raw.split("\\.", 2);
        if (parts.length != 2) {
            log.warn("推送 token 密文格式非法（缺 IV 分隔符），已按不可用 token 处理");
            return null;
        }
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(GCM_TAG_BITS, Base64.getUrlDecoder().decode(parts[0])));
            byte[] decrypted = cipher.doFinal(Base64.getUrlDecoder().decode(parts[1]));
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("推送 token 解密失败，已按不可用 token 处理: err={}", e.getMessage());
            return null;
        }
    }

    private SecretKeySpec key() throws Exception {
        String configured = properties.getTokenCryptoKey();
        if (!StringUtils.hasText(configured)) {
            // 正常情况下 validateKey() 已在启动期挡住；这里兜住「push 未启用却仍调用编解码」的路径，
            // 明确失败而不是退回某个兜底密钥——用错密钥加密出来的密文，将来谁也解不开。
            throw new IllegalStateException("未配置 lucky.im.push.token-crypto-key，无法加解密推送 token");
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(configured.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }

    private String base64(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
