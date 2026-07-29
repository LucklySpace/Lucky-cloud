package com.xy.lucky.translation.detector;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 轻量语言识别：优先保障 IM 在线链路低开销，后续可替换为 Lingua/FastText/CLD3。
 */
@Component
public class SimpleLanguageDetector implements LanguageDetector {

    @Override
    public String detect(String text) {
        if (!StringUtils.hasText(text)) {
            return "und";
        }
        int zh = 0;
        int ja = 0;
        int ko = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS) {
                zh++;
            } else if (block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA) {
                ja++;
            } else if (block == Character.UnicodeBlock.HANGUL_SYLLABLES) {
                ko++;
            } else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                latin++;
            }
        }
        if (ja > 0) {
            return "ja";
        }
        if (ko > 0) {
            return "ko";
        }
        if (zh > 0) {
            return "zh";
        }
        return latin > 0 ? "en" : "und";
    }
}
