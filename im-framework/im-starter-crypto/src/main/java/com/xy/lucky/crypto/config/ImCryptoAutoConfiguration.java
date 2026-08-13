package com.xy.lucky.crypto.config;

import com.xy.lucky.crypto.CryptoProperties;
import com.xy.lucky.crypto.core.crypto.domain.CryptoMode;
import com.xy.lucky.crypto.core.crypto.annotation.advice.DecryptRequestBodyAdvice;
import com.xy.lucky.crypto.core.crypto.annotation.advice.EncryptResponseBodyAdvice;
import com.xy.lucky.crypto.core.crypto.core.CryptoExecutor;
import com.xy.lucky.crypto.core.crypto.core.impl.AesAlgorithm;
import com.xy.lucky.crypto.core.crypto.core.impl.RsaAlgorithm;
import com.xy.lucky.crypto.core.sign.annotation.aspect.SignatureAspect;
import com.xy.lucky.crypto.core.sign.core.impl.HmacSha256Signature;
import com.xy.lucky.crypto.core.sign.core.impl.HmacSha512Signature;
import com.xy.lucky.crypto.exception.CryptoExceptionHandler;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 加解密模块自动配置类
 * <p>
 * 功能特性：
 * <ul>
 *   <li>支持 AES/RSA/SM4 多种加密算法</li>
 *   <li>支持接口级别的请求解密和响应加密</li>
 *   <li>支持 HMAC-SHA256/SHA512 签名验签</li>
 *   <li>支持类级别和方法级别注解</li>
 *   <li>支持时间戳和 nonce 防重放</li>
 *   <li>高性能：密钥缓存、Cipher 复用</li>
 * </ul>
 * <p>
 * 配置示例：
 * <pre>
 * security:
 *   enabled: true
 *   crypto:
 *     enabled: true
 *     aes-key: your-16-24-32-byte-key
 *     aes-mode: GCM
 *   sign:
 *     enabled: true
 *     secret: your-secret-key
 * </pre>
 */
@Slf4j
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "lucky.im.security", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(CryptoProperties.class)
public class ImCryptoAutoConfiguration {

    private final CryptoProperties properties;

    public ImCryptoAutoConfiguration(CryptoProperties properties) {
        this.properties = properties;
    }

    /**
     * 基础属性检查，提供友好提示日志
     */
    @PostConstruct
    public void validateProperties() {
        log.info("========== 加解密模块初始化 ==========");

        // 加密配置检查
        CryptoProperties.Crypto crypto = properties.getCrypto();
        if (crypto != null && crypto.isEnabled()) {
            // AES 密钥校验：默认模式为 AES/HYBRID 却无有效密钥时 fail-fast。
            // 传输加密缺密钥 = 「自以为加密实则未加密」，绝不能以此不安全配置启动。旧实现只 warn 后放行，
            // 启用后每个加密请求要到运行期才失败、极难定位，正是此前 dev 被迫「临时禁用加密以排查」的根因。
            if (usesAes(crypto)) {
                String aesKey = crypto.getAesKey();
                if (aesKey == null || aesKey.isBlank()) {
                    throw new IllegalStateException("加解密已启用且默认模式为 AES/HYBRID，但未配置 "
                            + "lucky.im.security.crypto.aes-key。请由部署环境注入 16/24/32 位密钥，"
                            + "或改用 RSA / 关闭加密——拒绝以「无密钥的伪加密」启动。");
                }
                int len = aesKey.length();
                if (len != 16 && len != 24 && len != 32) {
                    throw new IllegalStateException("AES 密钥长度非法(" + len
                            + ")：须为 16/24/32 位，分别对应 AES-128/192/256。");
                }
                log.info("✓ AES 加密已启用，模式: {}", crypto.getAesMode());
            }

            // RSA 检查
            if (crypto.getRsaPublicKey() != null) {
                log.info("✓ RSA 非对称加密已启用");
            }

            // 排除路径
            if (!crypto.getExcludePaths().isEmpty()) {
                log.info("✓ 加解密排除路径: {}", crypto.getExcludePaths());
            }
        } else {
            log.info("○ 加解密功能未启用");
        }

        // 签名配置检查
        CryptoProperties.Sign sign = properties.getSign();
        if (sign != null && sign.isEnabled()) {
            if (sign.getSecret() != null) {
                log.info("✓ 签名验签已启用，算法: {}", sign.getMode());
                if (sign.isNonceEnabled()) {
                    log.info("✓ 防重放 nonce 已启用，过期时间: {}秒", sign.getNonceExpireSeconds());
                }
            } else {
                log.warn("⚠ 签名密钥未配置，签名功能不可用");
            }
        } else {
            log.info("○ 签名验签功能未启用");
        }

        log.info("======================================");
    }

    /** 默认加密或解密模式是否会用到 AES 对称密钥（AES 或 HYBRID 中的 AES 段）。 */
    private static boolean usesAes(CryptoProperties.Crypto crypto) {
        return isAesMode(crypto.getDefaultEncrypt()) || isAesMode(crypto.getDefaultDecrypt());
    }

    private static boolean isAesMode(CryptoMode mode) {
        return mode == CryptoMode.AES || mode == CryptoMode.HYBRID;
    }

    /**
     * 加解密执行器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.crypto", name = "enabled", havingValue = "true", matchIfMissing = true)
    public CryptoExecutor cryptoExecutor() {
        return new CryptoExecutor(java.util.Collections.emptyList());
    }

    /**
     * AES 算法实现
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.crypto", name = "enabled", havingValue = "true", matchIfMissing = true)
    public AesAlgorithm aesAlgorithm() {
        return new AesAlgorithm();
    }

    /** RSA 仅在公钥存在时装配，避免无配置的占位实现污染算法集合。 */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.crypto", name = "rsa-public-key")
    public RsaAlgorithm rsaAlgorithm(CryptoProperties properties) {
        return new RsaAlgorithm(properties);
    }

    /**
     * 请求解密 Advice
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.crypto", name = "enabled", havingValue = "true", matchIfMissing = true)
    public DecryptRequestBodyAdvice decryptRequestBodyAdvice() {
        return new DecryptRequestBodyAdvice();
    }

    /**
     * 响应加密 Advice
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.crypto", name = "enabled", havingValue = "true", matchIfMissing = true)
    public EncryptResponseBodyAdvice encryptResponseBodyAdvice() {
        return new EncryptResponseBodyAdvice();
    }

    /**
     * HMAC-SHA256 签名实现
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.sign", name = "enabled", havingValue = "true", matchIfMissing = true)
    public HmacSha256Signature hmacSha256Signature() {
        return new HmacSha256Signature();
    }

    /**
     * HMAC-SHA512 签名实现
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.sign", name = "enabled", havingValue = "true", matchIfMissing = true)
    public HmacSha512Signature hmacSha512Signature() {
        return new HmacSha512Signature();
    }

    /**
     * 签名切面
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "lucky.im.security.sign", name = "enabled", havingValue = "true", matchIfMissing = true)
    public SignatureAspect signatureAspect() {
        return new SignatureAspect(java.util.Collections.emptyList());
    }

    @Bean
    @ConditionalOnMissingBean
    public CryptoExceptionHandler cryptoExceptionHandler() {
        return new CryptoExceptionHandler();
    }
}
