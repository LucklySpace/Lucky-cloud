package com.xy.lucky.sensitive.support;

import java.util.Map;

/**
 * 字符归一化器：把词库与输入文本统一折叠到同一「规范形」，对抗常见规避手法。
 * <p>构建词库与匹配文本<b>共用同一实例</b>，保证两侧折叠口径完全一致——否则词库按一种形态建、
 * 输入按另一种形态查，永远匹配不上。折叠顺序固定：
 * <ol>
 *   <li><b>全角→半角</b>：全角 ASCII(FF01–FF5E) 与全角空格(3000)，对抗「ｆｕｃｋ」「赌　博」；</li>
 *   <li><b>大小写</b>：{@code ignoreCase} 时转小写；</li>
 *   <li><b>等价字符映射</b>：形近字 / 繁简 / 变体（如西里尔「а」→拉丁「a」、「威」→「微」），
 *       映射键须以前两步的规范形给出。</li>
 * </ol>
 */
public final class CharNormalizer {

    /** 恒等归一化：任何字符原样返回。用于兼容不需要归一化的旧签名。 */
    public static final CharNormalizer IDENTITY = new CharNormalizer(false, false, Map.of());

    private final boolean foldWidth;
    private final boolean ignoreCase;
    private final Map<Character, Character> mappings;

    public CharNormalizer(boolean foldWidth, boolean ignoreCase, Map<Character, Character> mappings) {
        this.foldWidth = foldWidth;
        this.ignoreCase = ignoreCase;
        this.mappings = mappings == null || mappings.isEmpty() ? Map.of() : Map.copyOf(mappings);
    }

    /** 把单个字符折叠到规范形。 */
    public char normalize(char c) {
        char x = foldWidth ? foldWidth(c) : c;
        if (ignoreCase) {
            x = Character.toLowerCase(x);
        }
        Character mapped = mappings.get(x);
        return mapped != null ? mapped : x;
    }

    /** 全角 ASCII(FF01–FF5E)→半角、全角空格(3000)→半角空格；其余原样。 */
    private static char foldWidth(char c) {
        if (c == '　') {
            return ' ';
        }
        if (c >= '！' && c <= '～') {
            return (char) (c - 0xFEE0);
        }
        return c;
    }
}
