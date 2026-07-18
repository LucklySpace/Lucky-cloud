package com.xy.lucky.sensitive.support;

import com.xy.lucky.sensitive.SensitiveMatch;
import com.xy.lucky.sensitive.SensitiveWordRule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 不可变的 DFA 词库（构建后只读），基于确定有限自动机做 O(n) 扫描。
 * <p>
 * 构建一次、整体替换以实现热更新；匹配为「最长优先、非重叠」，支持忽略大小写与跳过干扰字符。
 */
public final class SensitiveWordDictionary {

    /** 空词库单例：任何文本都不命中。 */
    public static final SensitiveWordDictionary EMPTY = new SensitiveWordDictionary(new Node(), 0, false, Set.of());

    private final Node root;
    private final int wordCount;
    private final boolean ignoreCase;
    private final Set<Character> skipChars;

    private SensitiveWordDictionary(Node root, int wordCount, boolean ignoreCase, Set<Character> skipChars) {
        this.root = root;
        this.wordCount = wordCount;
        this.ignoreCase = ignoreCase;
        this.skipChars = skipChars;
    }

    /** 由旧版纯词集合构建模糊词库；忽略空白词。 */
    public static SensitiveWordDictionary build(Iterable<String> words, boolean ignoreCase, Set<Character> skipChars) {
        List<SensitiveWordRule> rules = new ArrayList<>();
        for (String word : words) {
            rules.add(SensitiveWordRule.fuzzy(word, null));
        }
        return buildRules(rules, ignoreCase, skipChars);
    }

    /** 由规则构建词库。调用方应将精确、模糊规则分别传入对应 skipChars 的词典。 */
    public static SensitiveWordDictionary buildRules(Iterable<SensitiveWordRule> rules,
                                                     boolean ignoreCase,
                                                     Set<Character> skipChars) {
        Node root = new Node();
        int count = 0;
        for (SensitiveWordRule rule : rules) {
            if (rule == null || rule.word() == null) {
                continue;
            }
            String w = rule.word().trim();
            if (w.isEmpty()) {
                continue;
            }
            Node node = root;
            for (int i = 0; i < w.length(); i++) {
                char raw = w.charAt(i);
                if (skipChars.contains(raw)) {
                    continue;
                }
                char c = normalize(raw, ignoreCase);
                node = node.children.computeIfAbsent(c, k -> new Node());
            }
            if (node != root && node.word == null) {
                node.word = w;
                node.replacement = rule.replacement();
                count++;
            }
        }
        return new SensitiveWordDictionary(root, count, ignoreCase, Set.copyOf(skipChars));
    }

    public int wordCount() {
        return wordCount;
    }

    public boolean isEmpty() {
        return wordCount == 0;
    }

    /**
     * 全文匹配：最长优先、非重叠。{@code stopAtFirst=true} 时命中一个即返回（探测用，省开销）。
     */
    public List<SensitiveMatch> matchAll(String text, boolean stopAtFirst) {
        List<SensitiveMatch> matches = new ArrayList<>();
        if (text == null || text.isEmpty() || wordCount == 0) {
            return matches;
        }
        int n = text.length();
        int i = 0;
        while (i < n) {
            int matchEnd = -1;
            String matchWord = null;
            String matchReplacement = null;
            Node node = root;
            int j = i;
            while (j < n) {
                char raw = text.charAt(j);
                // 匹配进行中允许跳过干扰字符（不在词首跳，避免全文空跳）
                if (node != root && skipChars.contains(raw)) {
                    j++;
                    continue;
                }
                Node child = node.children.get(normalize(raw, ignoreCase));
                if (child == null) {
                    break;
                }
                node = child;
                j++;
                if (node.word != null) {
                    matchEnd = j; // 记录最长命中，继续尝试更长
                    matchWord = node.word;
                    matchReplacement = node.replacement;
                }
            }
            if (matchEnd > i) {
                matches.add(new SensitiveMatch(matchWord, i, matchEnd, matchReplacement));
                if (stopAtFirst) {
                    return matches;
                }
                i = matchEnd; // 非重叠：跳过整段
            } else {
                i++;
            }
        }
        return matches;
    }

    private static char normalize(char c, boolean ignoreCase) {
        return ignoreCase ? Character.toLowerCase(c) : c;
    }

    /** DFA 节点：子节点 + 是否为词尾。 */
    private static final class Node {
        final Map<Character, Node> children = new HashMap<>();
        String word;
        String replacement;
    }
}
