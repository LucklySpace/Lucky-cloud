package com.xy.lucky.push.security;

import com.xy.lucky.push.config.PushProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 推送 token 的加解密。
 *
 * <h3>为什么这层必须有测试</h3>
 *
 * 它的失效方式全是**静默**的：
 * <ul>
 *   <li>往返对不上 → <b>存量 token 全部解不开</b>，所有人静默收不到推送；</li>
 *   <li>解码返回垃圾（而不是 null）→ 垃圾被当 token 发给厂商 → 厂商报错 →
 *       可能被判为 token 失效 → <b>设备被永久禁用</b>。</li>
 * </ul>
 */
class PushTokenCodecTest {

    private PushProperties properties;
    private PushTokenCodec codec;

    @BeforeEach
    void setUp() {
        properties = new PushProperties();
        properties.setEnabled(true);
        properties.setTokenCryptoEnabled(true);
        properties.setTokenCryptoKey("unit-test-key");
        codec = new PushTokenCodec(properties);
    }

    // ==================== 往返 ====================

    @ParameterizedTest
    @ValueSource(strings = {
            "simple-token",
            "fFcMt0k3n:APA91bH-xyz_123",     // FCM 那种带特殊字符的
            "0123456789abcdef0123456789abcdef", // APNs 那种定长十六进制
            "中文也要能过",
            "a",
    })
    void 加密后能原样解回来(String token) {
        String encoded = codec.encode(token);

        assertThat(encoded).isNotEqualTo(token);
        assertThat(codec.decode(encoded)).isEqualTo(token);
    }

    @Test
    void 密文带约定前缀_便于识别哪些是加密过的() {
        assertThat(codec.encode("t")).startsWith(properties.getTokenCryptoPrefix());
    }

    /** GCM 每次用随机 IV：同一明文两次加密的密文必须不同，否则密文可被比对关联。 */
    @Test
    void 相同明文两次加密得到不同密文_但都能解回原文() {
        String a = codec.encode("same-token");
        String b = codec.encode("same-token");

        assertThat(a).isNotEqualTo(b);
        assertThat(codec.decode(a)).isEqualTo("same-token");
        assertThat(codec.decode(b)).isEqualTo("same-token");
    }

    /** 重复 encode 不能套娃加密——否则解一次只剥掉一层，拿到的还是密文。 */
    @Test
    void 重复加密是幂等的() {
        String once = codec.encode("token");
        String twice = codec.encode(once);

        assertThat(twice).isEqualTo(once);
        assertThat(codec.decode(twice)).isEqualTo("token");
    }

    // ==================== 透传 ====================

    @Test
    void 未加密的存量token原样透传() {
        // 开启加密之前入库的明文 token 必须还能用，否则升级即全员失联
        assertThat(codec.decode("legacy-plain-token")).isEqualTo("legacy-plain-token");
    }

    @Test
    void 空值不处理() {
        assertThat(codec.encode(null)).isNull();
        assertThat(codec.encode("")).isEmpty();
        assertThat(codec.decode(null)).isNull();
        assertThat(codec.decode("")).isEmpty();
    }

    @Test
    void 关闭加密时不加密() {
        properties.setTokenCryptoEnabled(false);

        assertThat(codec.encode("token")).isEqualTo("token");
    }

    // ==================== 坏数据一律判为不可用 ====================

    /**
     * 换了密钥 → 老密文解不开。必须返回 null（＝这个 token 不可用），
     * 绝不能把密文当 token 发出去。
     */
    @Test
    void 换密钥后老密文解不开_返回null而不是密文() {
        String encoded = codec.encode("token");

        properties.setTokenCryptoKey("a-different-key");

        assertThat(codec.decode(encoded))
                .as("解不开就是不可用；把密文当 token 发给厂商会招来错误、甚至让设备被判失效")
                .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "enc:v1:",                  // 只有前缀
            "enc:v1:no-dot-separator",  // 缺分隔符
            "enc:v1:!!!.@@@",           // 非法 base64
            "enc:v1:.",                 // 两段都空
            "enc:v1:abc.",              // 密文段空
    })
    void 畸形密文返回null而不是原样返回(String malformed) {
        assertThat(codec.decode(malformed))
                .as("「%s」不是可用 token，原样返回等于把垃圾发给厂商", malformed)
                .isNull();
    }

    /** GCM 自带完整性校验：密文被篡改必须解不开，而不是解出脏数据。 */
    @Test
    void 密文被篡改时解不开() {
        String encoded = codec.encode("token");
        String tampered = encoded.substring(0, encoded.length() - 2) + "AA";

        assertThat(codec.decode(tampered)).isNull();
    }

    /**
     * 加密关掉了，但库里还是老密文——**必须仍然解得开**。
     *
     * <p>开关管的是「以后怎么写」，不是「怎么读已经写下的东西」。若关掉加密就直接透传密文，
     * 那串 `enc:v1:...` 会被当成设备 token 发给厂商：轻则推送全失败，重则被判成无效 token
     * 把用户设备永久禁用——而这一切只因为有人改了个开关。</p>
     */
    @Test
    void 关闭加密后仍能解开存量密文() {
        String encoded = codec.encode("token");

        properties.setTokenCryptoEnabled(false);

        assertThat(codec.decode(encoded))
                .as("开关只该影响写入，不该让已入库的密文变成垃圾")
                .isEqualTo("token");
    }

    // ==================== 密钥校验 ====================

    @Test
    void 推送启用且开了加密却没配密钥_启动即失败() {
        properties.setEnabled(true);
        properties.setTokenCryptoEnabled(true);
        properties.setTokenCryptoKey("");

        assertThatThrownBy(() -> new PushTokenCodec(properties).validateKey())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("token-crypto-key");
    }

    @Test
    void 推送未启用时不校验密钥_本地开发不受影响() {
        properties.setEnabled(false);
        properties.setTokenCryptoKey("");

        new PushTokenCodec(properties).validateKey(); // 不抛
    }

    @Test
    void 显式关闭加密时不校验密钥() {
        properties.setEnabled(true);
        properties.setTokenCryptoEnabled(false);
        properties.setTokenCryptoKey("");

        new PushTokenCodec(properties).validateKey(); // 不抛
    }

    @Test
    void 没配密钥时加密直接失败_而不是退回某个兜底密钥() {
        properties.setTokenCryptoKey("");

        assertThatThrownBy(() -> codec.encode("token"))
                .as("用兜底密钥加密出来的密文，换台机器/改配置后谁也解不开")
                .isInstanceOf(IllegalStateException.class);
    }
}
