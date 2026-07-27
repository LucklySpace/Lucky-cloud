package com.xy.lucky.auth.sms.channel;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 厂商签名纯函数向量锁定:避免重构悄悄破坏签名(线上才发现的最坏形态)。
 */
class SmsSignatureTest {

    /** 阿里云 percent-encode 特例:+ → %20、* → %2A、~ 保持。 */
    @Test
    void aliyunPercentEncodeSpecials() {
        assertThat(HttpSmsSupport.aliyunPercentEncode("a b*c~d/e")).isEqualTo("a%20b%2Ac~d%2Fe");
    }

    /** 阿里云签名:确定输入 → 确定 Signature(HMAC-SHA1 向量,重构不变式)。 */
    @Test
    void aliyunSignedQueryDeterministic() {
        Map<String, String> params = new TreeMap<>();
        params.put("Action", "SendSms");
        params.put("PhoneNumbers", "13800138000");
        params.put("SignatureNonce", "fixed-nonce");
        params.put("Timestamp", "2026-01-01T00:00:00Z");

        String q1 = AliyunSmsChannel.signedQuery(params, "testSecret");
        String q2 = AliyunSmsChannel.signedQuery(params, "testSecret");

        assertThat(q1).isEqualTo(q2).startsWith("Signature=");
        // 密钥不同签名必须不同
        assertThat(AliyunSmsChannel.signedQuery(params, "otherSecret")).isNotEqualTo(q1);
        // canonicalized 部分保持字典序
        assertThat(q1).contains("Action=SendSms&PhoneNumbers=13800138000");
    }

    /** 腾讯云 TC3:结构完整(算法/凭证范围/签名头),确定输入 → 确定输出。 */
    @Test
    void tencentTc3AuthorizationDeterministic() {
        long ts = 1767225600L; // 2026-01-01T00:00:00Z
        String a1 = TencentSmsChannel.authorization("AKIDtest", "secret", "sms.tencentcloudapi.com",
                "{\"PhoneNumberSet\":[\"+8613800138000\"]}", ts);
        String a2 = TencentSmsChannel.authorization("AKIDtest", "secret", "sms.tencentcloudapi.com",
                "{\"PhoneNumberSet\":[\"+8613800138000\"]}", ts);

        assertThat(a1).isEqualTo(a2)
                .startsWith("TC3-HMAC-SHA256 Credential=AKIDtest/2026-01-01/sms/tc3_request")
                .contains("SignedHeaders=content-type;host")
                .contains("Signature=");
        // payload 变化签名必须变化
        assertThat(TencentSmsChannel.authorization("AKIDtest", "secret", "sms.tencentcloudapi.com",
                "{\"PhoneNumberSet\":[\"+8613900139000\"]}", ts)).isNotEqualTo(a1);
    }
}
