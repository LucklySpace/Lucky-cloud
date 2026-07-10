package com.xy.lucky.auth.security.helper;

import com.xy.lucky.auth.security.config.RSAKeyProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import com.xy.lucky.security.util.RSAUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.security.PrivateKey;

/**
 * RSA 加解密助手
 *
 * <p>封装对 {@link RSAKeyProperties} 的访问，统一处理密钥平滑过渡逻辑。
 * 解密时优先使用当前密钥，失败后自动降级到前一版本密钥（过渡窗口内兼容旧加密数据）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CryptoHelper {

    private final RSAKeyProperties rsaKeyProperties;

    /**
     * 解密 RSA 密文，支持新旧密钥平滑过渡
     *
     * <p>Base64 URL 编码传输时空格会被替换为 {@code +}，需先还原再解密。
     *
     * @param encryptedText RSA 密文（可能含空格替换的 +）
     * @return 解密后的明文
     * @throws AuthenticationFailException 新旧密钥均无法解密时抛出
     */
    public String decrypt(String encryptedText) {
        // URL 传输时 + 被替换为空格，需还原
        String normalized = encryptedText.replace(' ', '+');

        try {
            return RSAUtil.decrypt(normalized, rsaKeyProperties.getPrivateKeyStr());
        } catch (Exception e) {
            log.debug("当前密钥解密失败，尝试前一版本密钥");
        }

        PrivateKey previousKey = rsaKeyProperties.getPreviousPrivateKey();
        if (previousKey != null) {
            try {
                return RSAUtil.decryptWithKey(normalized, previousKey);
            } catch (Exception e) {
                log.warn("前一版本密钥解密也失败");
            }
        }

        throw new AuthenticationFailException(ResultCode.AUTH_INVALID_CREDENTIALS);
    }

    /**
     * 使用当前 RSA 公钥加密明文
     *
     * @param plainText 明文
     * @return RSA 密文
     * @throws AuthenticationFailException 加密失败时抛出
     */
    public String encrypt(String plainText) {
        try {
            return RSAUtil.encrypt(plainText, rsaKeyProperties.getPublicKeyStr());
        } catch (Exception e) {
            log.error("RSA 加密失败", e);
            throw new AuthenticationFailException(ResultCode.AUTH_CRYPTO_FAILED);
        }
    }
}
