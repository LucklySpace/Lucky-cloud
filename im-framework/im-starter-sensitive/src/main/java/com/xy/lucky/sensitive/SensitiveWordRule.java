package com.xy.lucky.sensitive;

/**
 * 一条可执行的敏感词规则。
 *
 * @param word        词条原文
 * @param fuzzy       是否允许跳过配置的干扰字符
 * @param replacement 自定义替换文本；空值表示使用全局掩码字符
 */
public record SensitiveWordRule(String word, boolean fuzzy, String replacement) {

    public static SensitiveWordRule exact(String word, String replacement) {
        return new SensitiveWordRule(word, false, replacement);
    }

    public static SensitiveWordRule fuzzy(String word, String replacement) {
        return new SensitiveWordRule(word, true, replacement);
    }
}
