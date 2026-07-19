package com.xy.lucky.sensitive.support;

import com.xy.lucky.sensitive.SensitiveMatch;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.SensitiveWordProvider;
import com.xy.lucky.sensitive.SensitiveWordRule;
import com.xy.lucky.sensitive.SensitiveWordRuleProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基于 DFA 的敏感词过滤器：聚合多个 {@link SensitiveWordProvider} 取并集构建词库，
 * 词库以 {@code volatile} 引用持有，刷新时整体原子替换，读操作无锁、线程安全。
 */
@Slf4j
public class DfaSensitiveWordFilter implements SensitiveWordFilter, InitializingBean {

    private final List<SensitiveWordProvider> providers;
    private final List<SensitiveWordRuleProvider> ruleProviders;
    private final SensitiveWordProperties properties;
    private final Set<Character> skipChars;

    private volatile Snapshot snapshot = Snapshot.EMPTY;

    public DfaSensitiveWordFilter(List<SensitiveWordProvider> providers, SensitiveWordProperties properties) {
        this.providers = providers == null ? List.of() : providers;
        this.ruleProviders = List.of();
        this.properties = properties;
        this.skipChars = toCharSet(properties.getSkipChars());
    }

    /** 使用带匹配方式、替换文本的规则词源。 */
    public DfaSensitiveWordFilter(SensitiveWordRuleProvider provider, SensitiveWordProperties properties) {
        this.providers = List.of();
        this.ruleProviders = provider == null ? List.of() : List.of(provider);
        this.properties = properties;
        this.skipChars = toCharSet(properties.getSkipChars());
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
            Snapshot next = buildSnapshot(loadedRules);
            this.snapshot = next;
            log.info("敏感词库刷新完成: 词条数={}, 精确={}, 模糊={}, 词源数={}",
                    next.wordCount(), next.exact().wordCount(), next.fuzzy().wordCount(),
                    providers.size() + ruleProviders.size());
        } catch (Exception e) {
            // 保留旧词库，保证过滤能力不因一次加载失败而中断
            log.error("敏感词库刷新失败，沿用旧词库(词条数={})", snapshot.wordCount(), e);
        }
    }

    private Snapshot buildSnapshot(List<SensitiveWordRule> loadedRules) {
        Map<String, SensitiveWordRule> unique = new HashMap<>();
        for (SensitiveWordRule rule : loadedRules) {
            if (rule == null || rule.word() == null || rule.word().trim().isEmpty()) {
                continue;
            }
            String word = rule.word().trim();
            String normalized = properties.isIgnoreCase() ? word.toLowerCase(java.util.Locale.ROOT) : word;
            unique.put((rule.fuzzy() ? "F:" : "E:") + normalized,
                    new SensitiveWordRule(word, rule.fuzzy(), normalizeReplacement(rule.replacement())));
        }
        if (unique.isEmpty()) {
            return Snapshot.EMPTY;
        }
        List<SensitiveWordRule> exact = new ArrayList<>();
        List<SensitiveWordRule> fuzzy = new ArrayList<>();
        for (SensitiveWordRule rule : unique.values()) {
            (rule.fuzzy() ? fuzzy : exact).add(rule);
        }
        exact.sort(Comparator.comparing(SensitiveWordRule::word));
        fuzzy.sort(Comparator.comparing(SensitiveWordRule::word));
        return new Snapshot(
                SensitiveWordDictionary.buildRules(exact, properties.isIgnoreCase(), Set.of(),
                        properties.getLatinBoundaryMaxLength()),
                SensitiveWordDictionary.buildRules(fuzzy, properties.isIgnoreCase(), skipChars,
                        properties.getLatinBoundaryMaxLength()),
                unique.size());
    }

    private List<SensitiveMatch> matches(String text, boolean stopAtFirst) {
        if (text == null || text.isEmpty() || snapshot.wordCount() == 0) {
            return List.of();
        }
        List<SensitiveMatch> candidates = new ArrayList<>();
        candidates.addAll(snapshot.exact().matchAll(text, false));
        candidates.addAll(snapshot.fuzzy().matchAll(text, false));
        candidates.sort(Comparator.comparingInt(SensitiveMatch::begin)
                .thenComparing(Comparator.comparingInt(SensitiveMatch::end).reversed())
                .thenComparing(SensitiveMatch::word));
        List<SensitiveMatch> result = new ArrayList<>();
        int cursor = 0;
        for (SensitiveMatch candidate : candidates) {
            if (candidate.begin() < cursor) {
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

    private static String normalizeReplacement(String replacement) {
        return replacement == null || replacement.isEmpty() ? null : replacement;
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
                            int wordCount) {
        private static final Snapshot EMPTY =
                new Snapshot(SensitiveWordDictionary.EMPTY, SensitiveWordDictionary.EMPTY, 0);
    }
}
