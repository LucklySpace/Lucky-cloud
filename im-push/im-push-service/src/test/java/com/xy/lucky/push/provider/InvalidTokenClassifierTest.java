package com.xy.lucky.push.provider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 「token 是否已废」的判定。
 *
 * <p>判失效 → 设备被**永久禁用**（invalidate），只有用户重新注册才能恢复。故两类错判的代价
 * 完全不对称：误判 = 用户从此静默收不到推送；漏判 = 浪费几次重试。**本测试的重点是误判方向。**</p>
 */
class InvalidTokenClassifierTest {

    // ==================== 华为：文档化错误码 ====================

    @ParameterizedTest
    @ValueSource(strings = {"80100000", "80300007"})
    void 华为_文档化的token无效错误码直接判失效(String code) {
        // 码是契约、文案不是：即便厂商把 msg 换成中文，按码判定依然成立
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken(code, "参数错误")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "80200001", // OAuth 鉴权错误——是我们的凭证问题，不是用户 token 问题
            "80200003", // OAuth token 过期——同上，重新换 token 即可
            "80300002", // 无推送权限——配置问题
            "80300008", // 消息体过大——我们的问题
            "80300013", // 请求过于频繁——限流，重试即可
            "80100003", // 消息结构错误——我们的问题
    })
    void 华为_其它错误码不得判失效(String code) {
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken(code, "some error"))
                .as("码 %s 不是 token 问题，判失效会把用户的设备永久禁用", code)
                .isFalse();
    }

    /**
     * OAuth token 过期的文案里同时有 "token" 和 "expired"——**恰好命中旧的宽松启发式**。
     * 那说的是我们自己的 access token，不是用户设备的 push token。
     */
    @Test
    void 华为_oauth凭证过期不能误判成用户token失效() {
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken("80200003", "Oauth token expired"))
                .as("这是我们的 access token 过期，把用户设备禁用属于严重误伤")
                .isFalse();
    }

    @Test
    void 华为_文本兜底_明确的token失效仍能识别() {
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken("80999999", "The token is invalid")).isTrue();
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken("80999999", "token not exist")).isTrue();
    }

    // ==================== 小米：只有文本可依 ====================

    /**
     * 旧实现是 {@code contains("invalid") || contains("regid") || contains("registration")}
     * ——**只要消息里提到 regid 就判失效**。下面这些全是临时/配置问题，误判会把设备永久禁用。
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "regid list too long",              // 参数问题
            "too many regid in one request",    // 参数问题
            "rate limit exceeded for regid",    // 限流，重试即可
            "registration package mismatch",    // 包名配错
            "internal error processing regid",  // 服务端抖动
    })
    void 小米_提到regid的临时错误不得判失效(String reason) {
        assertThat(InvalidTokenClassifier.isXiaomiInvalidToken(22000, reason))
                .as("「%s」只是提到了 regid，把设备永久禁用属于误伤", reason)
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "invalid regid",
            "regid is invalid",
            "registration_id not exist",
            "the device is unregistered",
    })
    void 小米_明确的token失效要能识别(String reason) {
        assertThat(InvalidTokenClassifier.isXiaomiInvalidToken(21301, reason)).isTrue();
    }

    /** "invalid params" 里有 invalid、但跟 token 无关——旧实现会判失效。 */
    @Test
    void 小米_参数非法不是token失效() {
        assertThat(InvalidTokenClassifier.isXiaomiInvalidToken(10001, "invalid params"))
                .as("参数非法是我们的问题，不该让用户的设备陪葬")
                .isFalse();
    }

    // ==================== 共性 ====================

    @Test
    void 大小写不敏感() {
        assertThat(InvalidTokenClassifier.isXiaomiInvalidToken(1, "INVALID REGID")).isTrue();
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken("1", "Token Is Invalid")).isTrue();
    }

    @Test
    void 空值不炸也不误判() {
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken(null, null)).isFalse();
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken("", "")).isFalse();
        assertThat(InvalidTokenClassifier.isXiaomiInvalidToken(0, null)).isFalse();
    }

    /** 拿不准就当普通失败——漏判只是浪费重试，误判是永久伤害。 */
    @Test
    void 无法判断时倾向于不失效() {
        assertThat(InvalidTokenClassifier.isHuaweiInvalidToken("99999", "unknown error")).isFalse();
        assertThat(InvalidTokenClassifier.isXiaomiInvalidToken(99999, "unknown error")).isFalse();
    }
}
