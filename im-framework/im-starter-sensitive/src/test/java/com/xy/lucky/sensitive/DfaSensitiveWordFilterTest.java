package com.xy.lucky.sensitive;

import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class DfaSensitiveWordFilterTest {

    private DfaSensitiveWordFilter build(SensitiveWordProperties props, String... words) {
        DfaSensitiveWordFilter filter = new DfaSensitiveWordFilter(
                List.of(() -> List.of(words)), props);
        filter.afterPropertiesSet();
        return filter;
    }

    private SensitiveWordProperties props() {
        return new SensitiveWordProperties();
    }

    @Test
    void detectsAndMasks() {
        DfaSensitiveWordFilter filter = build(props(), "傻瓜", "fuck");
        assertThat(filter.contains("你这个傻瓜")).isTrue();
        assertThat(filter.filter("你这个傻瓜")).isEqualTo("你这个**");
        assertThat(filter.matchedWords("傻瓜 and fuck")).containsExactlyInAnyOrder("傻瓜", "fuck");
    }

    @Test
    void longestMatchWins() {
        DfaSensitiveWordFilter filter = build(props(), "日本", "日本鬼子");
        List<SensitiveMatch> matches = filter.matchAll("打倒日本鬼子");
        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).word()).isEqualTo("日本鬼子");
    }

    @Test
    void ignoreCaseByDefault() {
        DfaSensitiveWordFilter filter = build(props(), "fuck");
        assertThat(filter.contains("FuCk you")).isTrue();
    }

    @Test
    void skipCharsDefeatEvasion() {
        SensitiveWordProperties props = props();
        props.setSkipChars(" -*");
        DfaSensitiveWordFilter filter = build(props, "傻瓜");
        assertThat(filter.contains("傻 瓜")).isTrue();
        assertThat(filter.contains("傻-瓜")).isTrue();
    }

    @Test
    void emptyDictionaryIsSafeNoop() {
        DfaSensitiveWordFilter filter = build(props());
        assertThat(filter.contains("anything")).isFalse();
        assertThat(filter.filter("anything")).isEqualTo("anything");
        assertThat(filter.size()).isZero();
    }

    @Test
    void handlesNullAndEmpty() {
        DfaSensitiveWordFilter filter = build(props(), "x");
        assertThat(filter.contains(null)).isFalse();
        assertThat(filter.filter(null)).isNull();
        assertThat(filter.filter("")).isEmpty();
    }

    @Test
    void exactAndFuzzyRulesHaveDifferentEvasionSemantics() {
        SensitiveWordProperties props = props();
        DfaSensitiveWordFilter exact = new DfaSensitiveWordFilter(
                () -> List.of(SensitiveWordRule.exact("傻瓜", null)), props);
        DfaSensitiveWordFilter fuzzy = new DfaSensitiveWordFilter(
                () -> List.of(SensitiveWordRule.fuzzy("傻瓜", null)), props);
        exact.afterPropertiesSet();
        fuzzy.afterPropertiesSet();

        assertThat(exact.contains("傻瓜")).isTrue();
        assertThat(exact.contains("傻-瓜")).isFalse();
        assertThat(fuzzy.contains("傻-瓜")).isTrue();
        assertThat(fuzzy.matchedWords("你是傻-瓜")).containsExactly("傻瓜");
    }

    @Test
    void usesPerRuleReplacementWithoutChangingSurroundingText() {
        DfaSensitiveWordFilter filter = new DfaSensitiveWordFilter(
                () -> List.of(SensitiveWordRule.exact("联系方式", "[已隐藏]")), props());
        filter.afterPropertiesSet();

        assertThat(filter.filter("请留联系方式，谢谢")).isEqualTo("请留[已隐藏]，谢谢");
    }

    @Test
    void failedRefreshKeepsLastKnownGoodSnapshot() {
        AtomicBoolean fail = new AtomicBoolean();
        SensitiveWordRuleProvider provider = () -> {
            if (fail.get()) {
                throw new IllegalStateException("redis unavailable");
            }
            return List.of(SensitiveWordRule.exact("保留词", null));
        };
        DfaSensitiveWordFilter filter = new DfaSensitiveWordFilter(provider, props());
        filter.afterPropertiesSet();
        fail.set(true);

        filter.refresh();

        assertThat(filter.size()).isOne();
        assertThat(filter.contains("这里有保留词")).isTrue();
    }
}
