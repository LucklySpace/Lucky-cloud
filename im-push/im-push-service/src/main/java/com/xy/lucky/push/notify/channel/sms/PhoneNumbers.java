package com.xy.lucky.push.notify.channel.sms;

/**
 * 手机号 E.164 归一化小工具：去空白/连字符/括号，统一成 {@code +<国家码><号码>}，并判定泳道。
 *
 * <p>接受 {@code 13800138000}（裸号，补默认国家码）、{@code 8613800138000}（裸号已含默认国家码）、
 * {@code +8613800138000}、{@code 008613800138000} 四种输入。国家码 == 默认国家码走国内泳道，否则国际。
 * 刻意不引 libphonenumber——泳道判定只需「是否本国号码」这一个比特，前缀匹配即足够严谨，无需 30MB 元数据库。
 * 仅做形态归一，不校验号段有效性。</p>
 */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /**
     * 归一化结果。
     *
     * @param e164        +国家码+号码
     * @param national    去国家码本地号（非本国泳道时为 + 后全部数字——国际渠道只用 e164）
     * @param countryCode 国家码（不含 +；非本国泳道时为空串，精确切分交给国际渠道）
     * @param domestic    是否本国泳道
     */
    public record Normalized(String e164, String national, String countryCode, boolean domestic) {
    }

    /** 仅取 E.164 串；空/无数字返回 null。 */
    public static String normalize(String raw, String defaultCountryCode) {
        Normalized n = parse(raw, defaultCountryCode);
        return n == null ? null : n.e164();
    }

    /** 归一化 + 泳道判定；空/无数字返回 null。 */
    public static Normalized parse(String raw, String defaultCountryCode) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        boolean plus = trimmed.startsWith("+");
        // 保留起始 +，其余只留数字。
        String digits = trimmed.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return null;
        }
        String cc = defaultCountryCode == null ? "" : defaultCountryCode.replaceAll("[^0-9]", "");
        if (!plus && digits.startsWith("00")) {
            // 国际接入码 00 等价于 +。
            digits = digits.substring(2);
            plus = true;
        }
        if (plus) {
            return withCountryCode(digits, cc);
        }
        // 裸号已带默认国家码（如 8613800138000）视为已含国家码；否则补默认国家码
        if (!cc.isEmpty() && digits.startsWith(cc) && digits.length() > cc.length()) {
            return withCountryCode(digits, cc);
        }
        return new Normalized("+" + cc + digits, digits, cc, !cc.isEmpty());
    }

    private static Normalized withCountryCode(String digits, String cc) {
        if (!cc.isEmpty() && digits.startsWith(cc)) {
            return new Normalized("+" + digits, digits.substring(cc.length()), cc, true);
        }
        // 非本国:泳道判定只需「非本国」这一事实,国家码精确切分交给国际渠道(它们只用 E.164)
        return new Normalized("+" + digits, digits, "", false);
    }
}
