package com.xy.lucky.crypto.config;

import com.xy.lucky.crypto.CryptoProperties;
import com.xy.lucky.crypto.core.crypto.core.CryptoExecutor;
import com.xy.lucky.crypto.core.crypto.domain.CryptoMode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.*;

class ImCryptoAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ImCryptoAutoConfiguration.class));

    private static CryptoProperties props() {
        return new CryptoProperties();
    }

    /** 启用 + 默认 AES 却无密钥：拒绝以「无密钥的伪加密」启动。 */
    @Test
    void enabledAesWithoutKeyFailsFast() {
        CryptoProperties properties = props();
        properties.getCrypto().setEnabled(true);
        properties.getCrypto().setDefaultEncrypt(CryptoMode.AES);
        properties.getCrypto().setDefaultDecrypt(CryptoMode.AES);
        properties.getCrypto().setAesKey(null);

        assertThatThrownBy(() -> new ImCryptoAutoConfiguration(properties).validateProperties())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("aes-key");
    }

    /** 启用 + AES + 密钥长度非法：fail-fast。 */
    @Test
    void enabledAesWithBadKeyLengthFailsFast() {
        CryptoProperties properties = props();
        properties.getCrypto().setEnabled(true);
        properties.getCrypto().setAesKey("too-short");

        assertThatThrownBy(() -> new ImCryptoAutoConfiguration(properties).validateProperties())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("长度非法");
    }

    /** 启用 + AES + 合法 32 位密钥：正常放行。 */
    @Test
    void enabledAesWithValidKeyPasses() {
        CryptoProperties properties = props();
        properties.getCrypto().setEnabled(true);
        properties.getCrypto().setAesKey("0123456789abcdef0123456789abcdef");
        properties.getSign().setEnabled(false);

        assertThatCode(() -> new ImCryptoAutoConfiguration(properties).validateProperties())
                .doesNotThrowAnyException();
    }

    /** 关闭加密：不校验密钥（dev 明文联调不受影响）。 */
    @Test
    void disabledCryptoSkipsKeyValidation() {
        CryptoProperties properties = props();
        properties.getCrypto().setEnabled(false);
        properties.getSign().setEnabled(false);

        assertThatCode(() -> new ImCryptoAutoConfiguration(properties).validateProperties())
                .doesNotThrowAnyException();
    }

    /** 默认模式为 RSA 时不要求 AES 密钥。 */
    @Test
    void rsaModeDoesNotRequireAesKey() {
        CryptoProperties properties = props();
        properties.getCrypto().setEnabled(true);
        properties.getCrypto().setDefaultEncrypt(CryptoMode.RSA);
        properties.getCrypto().setDefaultDecrypt(CryptoMode.RSA);
        properties.getCrypto().setAesKey(null);
        properties.getSign().setEnabled(false);

        assertThatCode(() -> new ImCryptoAutoConfiguration(properties).validateProperties())
                .doesNotThrowAnyException();
    }

    /**
     * HTTP 传输加密关闭时，业务侧仍可使用底层 AES 引擎保护落盘/入队敏感数据。
     */
    @Test
    void disabledHttpCryptoStillProvidesWorkingAesExecutor() {
        contextRunner.withPropertyValues(
                        "lucky.im.security.enabled=true",
                        "lucky.im.security.crypto.enabled=false",
                        "lucky.im.security.crypto.aes-key=0123456789abcdef0123456789abcdef",
                        "lucky.im.security.sign.enabled=false"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(CryptoExecutor.class);

                    CryptoExecutor executor = context.getBean(CryptoExecutor.class);
                    String cipher = executor.encrypt("13800138000", CryptoMode.AES);
                    assertThat(cipher).isNotEqualTo("13800138000");
                    assertThat(executor.decrypt(cipher, CryptoMode.AES)).isEqualTo("13800138000");
                });
    }
}
