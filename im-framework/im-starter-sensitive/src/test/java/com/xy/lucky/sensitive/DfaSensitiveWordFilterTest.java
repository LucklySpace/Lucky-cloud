package com.xy.lucky.sensitive;

import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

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
    void shortLatinWordsRequireBoundary() {
        DfaSensitiveWordFilter filter = build(props(), "SM", "QQ", "3P");
        // 长词内的子串不再误杀
        assertThat(filter.contains("smoke test")).isFalse();
        assertThat(filter.contains("mp3player")).isFalse();
        // 独立出现、或与中文/分隔符相邻仍命中
        assertThat(filter.contains("加我QQ聊")).isTrue();
        assertThat(filter.contains("sm 用品")).isTrue();
        assertThat(filter.contains("卖3p资源")).isTrue();
    }

    @Test
    void longLatinWordsKeepSubstringMatch() {
        DfaSensitiveWordFilter filter = build(props(), "fuck");
        // 长度超过阈值(3)的拉丁词维持子串匹配，覆盖变体
        assertThat(filter.contains("fucking")).isTrue();
    }

    @Test
    void latinBoundaryCanBeDisabled() {
        SensitiveWordProperties props = props();
        props.setLatinBoundaryMaxLength(0);
        DfaSensitiveWordFilter filter = build(props, "SM");
        assertThat(filter.contains("smoke test")).isTrue();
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

    /** 全角字母规避：ｆｕｃｋ 应命中 fuck（默认开启全角→半角归一化）。 */
    @Test
    void fullWidthLettersAreNormalized() {
        DfaSensitiveWordFilter filter = build(props(), "fuck");
        assertThat(filter.contains("ｆｕｃｋ you")).isTrue();
    }

    /** 全角空格插入规避：赌　博 应命中 赌博（全角空格已并入默认干扰字符）。 */
    @Test
    void fullWidthSpaceIsSkipped() {
        DfaSensitiveWordFilter filter = build(props(), "赌博");
        assertThat(filter.contains("在线赌　博")).isTrue();
        assertThat(filter.contains("在线赌​博")).as("零宽字符同样跳过").isTrue();
    }

    /** 跨字表同形字规避：西里尔 с 冒充拉丁 c，fuсk 应命中 fuck（内置形近字表）。 */
    @Test
    void cyrillicHomoglyphsAreFolded() {
        DfaSensitiveWordFilter filter = build(props(), "fuck");
        assertThat(filter.contains("fuсk")).isTrue(); // с = 西里尔 с
    }

    /** 可配置等价字符映射：威→微 后，威信 命中 微信。 */
    @Test
    void configuredCharMappingsFoldVariants() {
        SensitiveWordProperties props = props();
        props.setCharMappings(Map.of("威", "微"));
        DfaSensitiveWordFilter filter = build(props, "微信");
        assertThat(filter.contains("加威信聊")).isTrue();
    }

    /** 关闭全角归一化后，全角变体不再命中（开关生效）。 */
    @Test
    void widthNormalizationCanBeDisabled() {
        SensitiveWordProperties props = props();
        props.setNormalizeWidth(false);
        DfaSensitiveWordFilter filter = build(props, "fuck");
        assertThat(filter.contains("ｆｕｃｋ")).isFalse();
    }

    /** 白名单豁免：敏感词「鸡」被白名单短语「鸡蛋」覆盖时不计，白名单外仍命中。 */
    @Test
    void whitelistExemptsCoveredMatches() {
        DfaSensitiveWordFilter filter = new DfaSensitiveWordFilter(
                () -> List.of(SensitiveWordRule.fuzzy("鸡", null)),
                props(),
                List.of(() -> List.of("鸡蛋")));
        filter.afterPropertiesSet();

        assertThat(filter.contains("我想吃鸡蛋")).as("被白名单短语覆盖，豁免").isFalse();
        assertThat(filter.contains("这只鸡")).as("白名单外仍命中").isTrue();
        assertThat(filter.filter("买鸡蛋和鸡肉")).as("鸡蛋豁免、鸡肉里的鸡仍脱敏").isEqualTo("买鸡蛋和*肉");
    }

    /**
     * 内容指纹门控：词库未变（含仅顺序不同）时跳过 DFA 重建、快照对象原样保留，
     * 定时刷新在稳态即为静默空操作；仅当词条真正增删改时才重建。
     */
    @Test
    void unchangedContentSkipsRebuildOrderIndependently() {
        AtomicReference<List<String>> words = new AtomicReference<>(List.of("傻瓜", "fuck"));
        DfaSensitiveWordFilter filter = new DfaSensitiveWordFilter(
                List.of((SensitiveWordProvider) words::get), props());
        filter.afterPropertiesSet();

        Object built = ReflectionTestUtils.getField(filter, "snapshot");
        // 内容不变：跳过重建，快照对象原样保留
        filter.refresh();
        assertThat(ReflectionTestUtils.getField(filter, "snapshot")).isSameAs(built);
        // 仅顺序不同、集合相同：指纹与迭代顺序无关，仍视为无变化
        words.set(List.of("fuck", "傻瓜"));
        filter.refresh();
        assertThat(ReflectionTestUtils.getField(filter, "snapshot")).isSameAs(built);
        // 内容改变：重建并生效
        words.set(List.of("傻瓜", "fuck", "垃圾"));
        filter.refresh();
        assertThat(ReflectionTestUtils.getField(filter, "snapshot")).isNotSameAs(built);
        assertThat(filter.size()).isEqualTo(3);
        assertThat(filter.contains("你是垃圾")).isTrue();
    }
}
