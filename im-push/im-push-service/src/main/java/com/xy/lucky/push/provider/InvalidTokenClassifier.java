package com.xy.lucky.push.provider;

import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Set;

/**
 * 判断厂商返回的错误是不是「这个 token 已经废了」。
 *
 * <h3>为什么必须保守</h3>
 *
 * 判定为失效的后果是 {@code PushDeviceService.invalidate}：设备被**永久禁用**
 * （status=DISABLED、notificationEnabled=false），只有用户重新注册 token 才能恢复。
 * 两类错判的代价完全不对称：
 *
 * <ul>
 *   <li><b>误判为失效</b>（把活 token 标死）→ 该用户从此收不到任何推送，且没有任何提示。不可接受。</li>
 *   <li><b>漏判</b>（对死 token 继续重试）→ 浪费几次重试，有 maxAttempts 封顶。可接受。</li>
 * </ul>
 *
 * 所以规则是：**只有高置信信号才判失效，拿不准一律当普通失败**。
 *
 * <h3>已知局限</h3>
 *
 * 除华为有明确错误码外，其余通道只能靠厂商返回的**人类可读消息**做文本判断。这是脆的：
 * 厂商改文案或返回中文，判断就会失效（表现为死 token 一直重试，属于可接受的那一侧）。
 * 要做扎实，应改为按各厂商**文档化的错误码**判定——需要照厂商文档逐个核对，此处未做。
 */
public final class InvalidTokenClassifier {

    private InvalidTokenClassifier() {
    }

    /**
     * 华为文档化的「token 无效」错误码。
     *
     * <p>80100000 = 部分 token 无效；80300007 = 全部 token 无效。我们每次只发一个 token，
     * 故两者都意味着「这个 token 废了」。以错误码判定优于文本判定：码是契约，文案不是。</p>
     */
    private static final Set<String> HUAWEI_INVALID_TOKEN_CODES = Set.of("80100000", "80300007");

    /**
     * 华为文档里有明确含义的错误码全集。
     *
     * <p>认得的码<b>一律按码定</b>，不再看文案——文案会骗人：{@code 80200003 "Oauth token expired"}
     * 说的是<b>我们自己的 access token</b> 过期（换个 token 重试即可），但文案里同时有 "token" 和
     * "expired"，纯文本判断会把它当成<b>用户设备 token 失效</b>，进而把人家的设备永久禁用。</p>
     */
    private static final Set<String> HUAWEI_KNOWN_CODES = Set.of(
            "80000000", // 成功
            "80100000", // 部分 token 无效 → 单 token 场景即失效
            "80100001", // 参数错误
            "80100003", // 消息结构错误
            "80100004", // 消息已过期
            "80200001", // OAuth 鉴权错误
            "80200003", // OAuth token 过期
            "80300002", // 无推送权限
            "80300007", // 全部 token 无效 → 失效
            "80300008", // 消息体过大
            "80300010", // token 数量超限
            "80300013"  // 请求过于频繁
    );

    /** 指向「token 这个东西」的词。 */
    private static final Set<String> TOKEN_WORDS =
            Set.of("token", "regid", "registration", "registration_id", "device");

    /** 指向「它已经不可用了」的词。 */
    private static final Set<String> INVALIDITY_WORDS =
            Set.of("invalid", "not exist", "notexist", "expired", "unregistered", "not registered");

    /**
     * 华为：**认得的码按码定，认不得才看文案**。
     *
     * <p>不能"先按码判失效、再退回文本"——那样 {@code 80200003 "Oauth token expired"} 会被文本兜底
     * 判成失效（见 {@link #HUAWEI_KNOWN_CODES}）。码认得就说明我们知道它是什么意思，文案再像也不该动摇。</p>
     */
    public static boolean isHuaweiInvalidToken(String code, String message) {
        String trimmed = StringUtils.hasText(code) ? code.trim() : "";
        if (HUAWEI_KNOWN_CODES.contains(trimmed)) {
            return HUAWEI_INVALID_TOKEN_CODES.contains(trimmed);
        }
        return looksInvalid(code, message);
    }

    /** 小米：无可靠的文档化错误码可依，只做保守文本判定。 */
    public static boolean isXiaomiInvalidToken(int code, String reason) {
        return looksInvalid(String.valueOf(code), reason);
    }

    /**
     * 保守文本判定：**同时**出现「token 类词」与「失效类词」才算数。
     *
     * <p>不能只要出现 token 类词就判失效——限流、参数非法、包名不匹配之类的消息里也会提到
     * regid / token，那些是临时或配置问题，把设备永久禁用属于严重误伤。</p>
     */
    private static boolean looksInvalid(String code, String message) {
        String text = ((code == null ? "" : code) + " " + (message == null ? "" : message))
                .toLowerCase(Locale.ROOT);
        return containsAny(text, TOKEN_WORDS) && containsAny(text, INVALIDITY_WORDS);
    }

    private static boolean containsAny(String text, Set<String> words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
