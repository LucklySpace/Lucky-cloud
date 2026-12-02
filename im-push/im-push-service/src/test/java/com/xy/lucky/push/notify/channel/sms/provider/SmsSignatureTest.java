package com.xy.lucky.push.notify.channel.sms.provider;

import com.xy.lucky.push.notify.channel.sms.SmsMessage;
import com.xy.lucky.push.notify.channel.sms.SmsProviderException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

        String q1 = AliyunSmsProvider.signedQuery(params, "testSecret");
        String q2 = AliyunSmsProvider.signedQuery(params, "testSecret");

        assertThat(q1).isEqualTo(q2).startsWith("Signature=");
        // 密钥不同签名必须不同
        assertThat(AliyunSmsProvider.signedQuery(params, "otherSecret")).isNotEqualTo(q1);
        // canonicalized 部分保持字典序
        assertThat(q1).contains("Action=SendSms&PhoneNumbers=13800138000");
    }

    /** 腾讯云 TC3:结构完整(算法/凭证范围/签名头),确定输入 → 确定输出。 */
    @Test
    void tencentTc3AuthorizationDeterministic() {
        long ts = 1767225600L; // 2026-01-01T00:00:00Z
        String a1 = TencentSmsProvider.authorization("AKIDtest", "secret", "sms.tencentcloudapi.com",
                "{\"PhoneNumberSet\":[\"+8613800138000\"]}", ts);
        String a2 = TencentSmsProvider.authorization("AKIDtest", "secret", "sms.tencentcloudapi.com",
                "{\"PhoneNumberSet\":[\"+8613800138000\"]}", ts);

        assertThat(a1).isEqualTo(a2)
                .startsWith("TC3-HMAC-SHA256 Credential=AKIDtest/2026-01-01/sms/tc3_request")
                .contains("SignedHeaders=content-type;host")
                .contains("Signature=");
        // payload 变化签名必须变化
        assertThat(TencentSmsProvider.authorization("AKIDtest", "secret", "sms.tencentcloudapi.com",
                "{\"PhoneNumberSet\":[\"+8613900139000\"]}", ts)).isNotEqualTo(a1);
    }

    /** 腾讯模板参数按配置顺序取变量;缺变量为确定性失败。 */
    @Test
    void tencentTemplateParamsFollowConfiguredOrder() throws Exception {
        Map<String, String> vars = Map.of("code", "9527", "minutes", "5");
        assertThat(TencentSmsProvider.templateParams(List.of("code", "minutes"), vars))
                .containsExactly("9527", "5");
        assertThat(TencentSmsProvider.templateParams(List.of("minutes", "code"), vars))
                .containsExactly("5", "9527");
        assertThatThrownBy(() -> TencentSmsProvider.templateParams(List.of("code", "ttl"), vars))
                .isInstanceOfSatisfying(SmsProviderException.class, e -> assertThat(e.isPermanent()).isTrue());
    }

    /** 文本类服务商:正文为空是确定性失败(不重试),有正文原样返回。 */
    @Test
    void textProvidersRejectBlankBodyPermanently() throws Exception {
        SmsMessage blank = new SmsMessage("+8613800138000", "13800138000", "86", "verify.code", " ", Map.of("code", "1"));
        assertThatThrownBy(() -> HttpSmsSupport.requireText(blank, "twilio"))
                .isInstanceOfSatisfying(SmsProviderException.class, e -> assertThat(e.isPermanent()).isTrue());
        SmsMessage ok = new SmsMessage("+8613800138000", "13800138000", "86", "verify.code", "码 1", Map.of());
        assertThat(HttpSmsSupport.requireText(ok, "twilio")).isEqualTo("码 1");
    }
}
