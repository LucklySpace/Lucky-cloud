package com.xy.lucky.sensitive.support;

import com.xy.lucky.sensitive.SensitiveMatch;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.SensitiveWordProvider;
import com.xy.lucky.sensitive.SensitiveWordRule;
import com.xy.lucky.sensitive.SensitiveWordRuleProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * 基于 DFA 的敏感词过滤器：聚合多个 {@link SensitiveWordProvider} 取并集构建词库，
 * 词库以 {@code volatile} 引用持有，刷新时整体原子替换，读操作无锁、线程安全。
 */
@Slf4j
public class DfaSensitiveWordFilter implements SensitiveWordFilter, InitializingBean {

    private final List<SensitiveWordProvider> providers;
    private final List<SensitiveWordRuleProvider> ruleProviders;
    /** 白名单词源：命中被白名单短语覆盖的敏感词将被豁免（allow 优先于 deny），用于治理误杀。 */
    private final List<SensitiveWordProvider> whitelistProviders;
    private final SensitiveWordProperties properties;
    private final Set<Character> skipChars;
    private final CharNormalizer normalizer;

    private volatile Snapshot snapshot = Snapshot.EMPTY;

    public DfaSensitiveWordFilter(List<SensitiveWordProvider> providers, SensitiveWordProperties properties) {
        this.providers = providers == null ? List.of() : providers;
        this.ruleProviders = List.of();
        this.whitelistProviders = List.of();
        this.properties = properties;
        this.skipChars = toCharSet(properties.getSkipChars());
        this.normalizer = buildNormalizer(properties);
    }

    /** 使用带匹配方式、替换文本的规则词源。 */
    public DfaSensitiveWordFilter(SensitiveWordRuleProvider provider, SensitiveWordProperties properties) {
        this(provider, properties, List.of());
    }

    /** 规则词源 + 白名单词源：白名单命中区间内的敏感词被豁免。 */
    public DfaSensitiveWordFilter(SensitiveWordRuleProvider provider, SensitiveWordProperties properties,
                                  List<SensitiveWordProvider> whitelistProviders) {
        this.providers = List.of();
        this.ruleProviders = provider == null ? List.of() : List.of(provider);
        this.whitelistProviders = whitelistProviders == null ? List.of() : List.copyOf(whitelistProviders);
        this.properties = properties;
        this.skipChars = toCharSet(properties.getSkipChars());
        this.normalizer = buildNormalizer(properties);
    }

    @Override
    public void afterPropertiesSet() {
        refresh();
    }

    @Override
    public boolean contains(String text) {
        return !matches(text, true).isEmpty();
    }

    @Override
    public List<SensitiveMatch> matchAll(String text) {
        return matches(text, false);
    }

    @Override
    public Set<String> matchedWords(String text) {
        List<SensitiveMatch> matches = matches(text, false);
        Set<String> words = new LinkedHashSet<>(matches.size());
        for (SensitiveMatch match : matches) {
            words.add(match.word());
        }
        return words;
    }

    @Override
    public String filter(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        List<SensitiveMatch> matches = matches(text, false);
        if (matches.isEmpty()) {
            return text;
        }
        StringBuilder result = new StringBuilder(text.length());
        int cursor = 0;
        for (SensitiveMatch match : matches) {
            result.append(text, cursor, match.begin());
            if (match.replacement() != null && !match.replacement().isEmpty()) {
                result.append(match.replacement());
            } else {
                result.append(String.valueOf(properties.getMaskChar()).repeat(match.end() - match.begin()));
            }
            cursor = match.end();
        }
        return result.append(text, cursor, text.length()).toString();
    }

    @Override
    public int size() {
        return snapshot.wordCount();
    }

    @Override
    public synchronized void refresh() {
        try {
            List<SensitiveWordRule> loadedRules = new ArrayList<>();
            for (SensitiveWordProvider provider : providers) {
                Collection<String> loaded = provider.loadWords();
                if (loaded != null) {
                    for (String word : loaded) {
                        loadedRules.add(SensitiveWordRule.fuzzy(word, null));
                    }
                }
            }
            for (SensitiveWordRuleProvider provider : ruleProviders) {
                Collection<SensitiveWordRule> loaded = provider.loadRules();
                if (loaded != null) {
                    loadedRules.addAll(loaded);
                }
            }
            Map<String, SensitiveWordRule> unique = collectUnique(loadedRules);
            Map<String, String> whitelist = loadWhitelist();
            // 无敏感词时白名单无意义：指纹恒为 0，避免「空 deny + 有 allow」被每 tick 误判为变更而重建刷屏。
            long fingerprint = unique.isEmpty() ? 0L
                    : fingerprintOf(unique) * 31 + fingerprintOfWords(whitelist.keySet());
            if (fingerprint == snapshot.fingerprint()) {
                // 词库无实质变化：跳过昂贵的 DFA 重建，定时刷新在稳态即为静默空操作，不再逐 tick 刷屏。
                log.debug("敏感词库无变化，跳过重建: 过滤器={}, 词条数={}", getClass().getSimpleName(), snapshot.wordCount());
                return;
            }
            this.snapshot = unique.isEmpty() ? Snapshot.EMPTY : buildSnapshot(unique, whitelist, fingerprint);
            log.info("敏感词库刷新完成: 过滤器={}, 词条数={}, 精确={}, 模糊={}, 白名单={}, 词源数={}",
                    getClass().getSimpleName(), snapshot.wordCount(), snapshot.exact().wordCount(),
                    snapshot.fuzzy().wordCount(), snapshot.whitelist().wordCount(), providers.size() + ruleProviders.size());
        } catch (Exception e) {
            // 保留旧词库，保证过滤能力不因一次加载失败而中断
            log.error("敏感词库刷新失败，沿用旧词库(词条数={})", snapshot.wordCount(), e);
        }
    }

    /** 归一化去重：按「匹配方式 + 忽略大小写后的词」为键取并集，值保留原词与替换文本。 */
    private Map<String, SensitiveWordRule> collectUnique(List<SensitiveWordRule> loadedRules) {
        Map<String, SensitiveWordRule> unique = new HashMap<>();
        for (SensitiveWordRule rule : loadedRules) {
            if (rule == null || rule.word() == null || rule.word().trim().isEmpty()) {
                continue;
            }
            String word = rule.word().trim();
            String normalized = normalizeKey(word);
            unique.put((rule.fuzzy() ? "F:" : "E:") + normalized,
                    new SensitiveWordRule(word, rule.fuzzy(), normalizeReplacement(rule.replacement())));
        }
        return unique;
    }

    /**
     * 词库内容指纹：与 {@link HashMap} 迭代顺序无关的 64 位摘要，覆盖「匹配方式键 + 替换词 + 词条数」。
     * 词源顺序变化不误判为变更；任一词的增删改都会改变指纹，据此门控是否重建 DFA。
     */
    private static long fingerprintOf(Map<String, SensitiveWordRule> unique) {
        long acc = 0L;
        for (Map.Entry<String, SensitiveWordRule> entry : unique.entrySet()) {
            String replacement = entry.getValue().replacement();
            // 逐条混淆后相加：加法可交换，故与遍历顺序无关
            acc += entry.getKey().hashCode() * 1099511628211L + (replacement == null ? 0 : replacement.hashCode());
        }
        return acc * 1000003L + unique.size();
    }

    private Snapshot buildSnapshot(Map<String, SensitiveWordRule> unique, Map<String, String> whitelist, long fingerprint) {
        List<SensitiveWordRule> exact = new ArrayList<>();
        List<SensitiveWordRule> fuzzy = new ArrayList<>();
        for (SensitiveWordRule rule : unique.values()) {
            (rule.fuzzy() ? fuzzy : exact).add(rule);
        }
        exact.sort(Comparator.comparing(SensitiveWordRule::word));
        fuzzy.sort(Comparator.comparing(SensitiveWordRule::word));
        return new Snapshot(
                SensitiveWordDictionary.buildRules(exact, normalizer, Set.of(),
                        properties.getLatinBoundaryMaxLength()),
                SensitiveWordDictionary.buildRules(fuzzy, normalizer, skipChars,
                        properties.getLatinBoundaryMaxLength()),
                buildWhitelist(whitelist),
                unique.size(),
                fingerprint);
    }

    /** 白名单按模糊规则建库（同样折叠全角 / 干扰字符，防止白名单被规避绕过）。 */
    private SensitiveWordDictionary buildWhitelist(Map<String, String> whitelist) {
        if (whitelist.isEmpty()) {
            return SensitiveWordDictionary.EMPTY;
        }
        List<SensitiveWordRule> rules = new ArrayList<>(whitelist.size());
        for (String word : whitelist.values()) {
            rules.add(SensitiveWordRule.fuzzy(word, null));
        }
        return SensitiveWordDictionary.buildRules(rules, normalizer, skipChars, properties.getLatinBoundaryMaxLength());
    }

    /** 加载白名单词：按归一化键去重（键供指纹、值供建库）。 */
    private Map<String, String> loadWhitelist() {
        Map<String, String> allow = new HashMap<>();
        for (SensitiveWordProvider provider : whitelistProviders) {
            Collection<String> loaded = provider.loadWords();
            if (loaded == null) {
                continue;
            }
            for (String word : loaded) {
                if (word == null) {
                    continue;
                }
                String trimmed = word.trim();
                if (!trimmed.isEmpty()) {
                    allow.putIfAbsent(normalizeKey(trimmed), trimmed);
                }
            }
        }
        return allow;
    }

    /** 白名单指纹：与顺序无关，任一白名单词增删都改变它，据此连同敏感词一起门控重建。 */
    private static long fingerprintOfWords(Set<String> normalizedKeys) {
        long acc = 0L;
        for (String key : normalizedKeys) {
            acc += key.hashCode() * 1099511628211L;
        }
        return acc * 1000003L + normalizedKeys.size();
    }

    private List<SensitiveMatch> matches(String text, boolean stopAtFirst) {
        Snapshot snap = snapshot; // 读一次 volatile，保证本次匹配用同一份词库
        if (text == null || text.isEmpty() || snap.wordCount() == 0) {
            return List.of();
        }
        List<SensitiveMatch> candidates = new ArrayList<>();
        candidates.addAll(snap.exact().matchAll(text, false));
        candidates.addAll(snap.fuzzy().matchAll(text, false));
        candidates.sort(Comparator.comparingInt(SensitiveMatch::begin)
                .thenComparing(Comparator.comparingInt(SensitiveMatch::end).reversed())
                .thenComparing(SensitiveMatch::word));
        // 白名单豁免：落在白名单短语命中区间内的敏感词不计（allow 优先于 deny，治理误杀）
        List<SensitiveMatch> allowSpans = snap.whitelist().isEmpty()
                ? List.of() : snap.whitelist().matchAll(text, false);
        List<SensitiveMatch> result = new ArrayList<>();
        int cursor = 0;
        for (SensitiveMatch candidate : candidates) {
            if (candidate.begin() < cursor) {
                continue;
            }
            if (coveredByAllow(candidate, allowSpans)) {
                continue;
            }
            result.add(candidate);
            if (stopAtFirst) {
                break;
            }
            cursor = candidate.end();
        }
        return result;
    }

    /** 命中是否与任一白名单区间相交（相交即豁免）。 */
    private static boolean coveredByAllow(SensitiveMatch match, List<SensitiveMatch> allowSpans) {
        for (SensitiveMatch allow : allowSpans) {
            if (allow.begin() < match.end() && match.begin() < allow.end()) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeReplacement(String replacement) {
        return replacement == null || replacement.isEmpty() ? null : replacement;
    }

    /** 用与匹配一致的归一化器折叠整词，作为去重键，使全角 / 大小写 / 等价字符的同词只留一份。 */
    private String normalizeKey(String word) {
        StringBuilder sb = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            sb.append(normalizer.normalize(word.charAt(i)));
        }
        return sb.toString();
    }

    /** 从配置装配归一化器：全角折叠 + 大小写 + 等价字符映射（资源文件 + 配置追加，配置优先）。 */
    private static CharNormalizer buildNormalizer(SensitiveWordProperties properties) {
        Map<Character, Character> mappings = new HashMap<>();
        loadMappingResource(properties.getCharMappingResource(), mappings);
        if (properties.getCharMappings() != null) {
            properties.getCharMappings().forEach((from, to) -> putFirstChar(mappings, from, to));
        }
        return new CharNormalizer(properties.isNormalizeWidth(), properties.isIgnoreCase(), mappings);
    }

    /** 从 classpath 资源加载等价字符映射（{@code from=to} 行，UTF-8，# 注释）；缺失 / 失败均不阻断启动。 */
    private static void loadMappingResource(String resource, Map<Character, Character> target) {
        if (resource == null || resource.isBlank()) {
            return;
        }
        try (InputStream is = DfaSensitiveWordFilter.class.getClassLoader().getResourceAsStream(resource)) {
            if (is == null) {
                return;
            }
            Properties props = new Properties();
            props.load(new InputStreamReader(is, StandardCharsets.UTF_8));
            props.forEach((k, v) -> putFirstChar(target, String.valueOf(k), String.valueOf(v)));
        } catch (Exception e) {
            log.warn("加载敏感词等价字符映射资源失败(跳过): {}", resource, e);
        }
    }

    private static void putFirstChar(Map<Character, Character> target, String from, String to) {
        if (from != null && !from.isEmpty() && to != null && !to.isEmpty()) {
            target.put(from.charAt(0), to.charAt(0));
        }
    }

    private static Set<Character> toCharSet(String chars) {
        if (chars == null || chars.isEmpty()) {
            return Set.of();
        }
        List<Character> list = new ArrayList<>(chars.length());
        for (int i = 0; i < chars.length(); i++) {
            list.add(chars.charAt(i));
        }
        return Set.copyOf(list);
    }

    private record Snapshot(SensitiveWordDictionary exact,
                            SensitiveWordDictionary fuzzy,
                            SensitiveWordDictionary whitelist,
                            int wordCount,
                            long fingerprint) {
        private static final Snapshot EMPTY = new Snapshot(SensitiveWordDictionary.EMPTY,
                SensitiveWordDictionary.EMPTY, SensitiveWordDictionary.EMPTY, 0, 0L);
    }
}
