package com.xy.lucky.sensitive;

/** 一次命中：规范词、原文位置和可选自定义替换文本。 */
public record SensitiveMatch(String word, int begin, int end, String replacement) {

    public SensitiveMatch(String word, int begin, int end) {
        this(word, begin, end, null);
    }
}
