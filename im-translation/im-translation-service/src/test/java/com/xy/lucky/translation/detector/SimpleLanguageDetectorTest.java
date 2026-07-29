package com.xy.lucky.translation.detector;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SimpleLanguageDetectorTest {

    private final SimpleLanguageDetector detector = new SimpleLanguageDetector();

    @Test
    void detectsCommonImLanguagesWithLowCostHeuristics() {
        assertThat(detector.detect("你好，很高兴认识你")).isEqualTo("zh");
        assertThat(detector.detect("Hello, nice to meet you")).isEqualTo("en");
        assertThat(detector.detect("こんにちは")).isEqualTo("ja");
        assertThat(detector.detect("안녕하세요")).isEqualTo("ko");
    }

    @Test
    void returnsUndForBlankOrSymbolOnlyText() {
        assertThat(detector.detect("")).isEqualTo("und");
        assertThat(detector.detect("😊🎉")).isEqualTo("und");
    }
}
