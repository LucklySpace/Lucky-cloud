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
    public static final SensitiveWordDictionary EMPTY =
            new SensitiveWordDictionary(new Node(), 0, CharNormalizer.IDENTITY, Set.of());

    private final Node root;
    private final int wordCount;
    private final CharNormalizer normalizer;
    private final Set<Character> skipChars;

    private SensitiveWordDictionary(Node root, int wordCount, CharNormalizer normalizer, Set<Character> skipChars) {
        this.root = root;
        this.wordCount = wordCount;
        this.normalizer = normalizer;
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

    /** 兼容旧签名：拉丁短词边界保护取默认阈值 3。 */
    public static SensitiveWordDictionary buildRules(Iterable<SensitiveWordRule> rules,
                                                     boolean ignoreCase,
                                                     Set<Character> skipChars) {
        return buildRules(rules, ignoreCase, skipChars, 3);
    }

    /** 兼容旧签名：用只做大小写折叠的归一化器（不折叠全角、无等价映射），保持原有行为。 */
    public static SensitiveWordDictionary buildRules(Iterable<SensitiveWordRule> rules,
                                                     boolean ignoreCase,
                                                     Set<Character> skipChars,
                                                     int latinBoundaryMaxLength) {
        return buildRules(rules, new CharNormalizer(false, ignoreCase, Map.of()), skipChars, latinBoundaryMaxLength);
    }

    /**
     * 由规则构建词库。调用方应将精确、模糊规则分别传入对应 skipChars 的词典。
     * <p>词库构建与后续匹配<b>共用传入的 {@code normalizer}</b>，两侧折叠口径一致（全角/大小写/等价字符）。
     *
     * @param latinBoundaryMaxLength 长度不超过该值的纯 ASCII 字母数字词要求词边界命中；{@code <=0} 关闭
     */
    public static SensitiveWordDictionary buildRules(Iterable<SensitiveWordRule> rules,
                                                     CharNormalizer normalizer,
                                                     Set<Character> skipChars,
                                                     int latinBoundaryMaxLength) {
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
                char c = normalizer.normalize(raw);
                node = node.children.computeIfAbsent(c, k -> new Node());
            }
            if (node != root && node.word == null) {
                node.word = w;
                node.replacement = rule.replacement();
                node.requireBoundary = latinBoundaryMaxLength > 0
                        && w.length() <= latinBoundaryMaxLength
                        && isPureAsciiAlnum(w);
                count++;
            }
        }
        return new SensitiveWordDictionary(root, count, normalizer, Set.copyOf(skipChars));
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
                Node child = node.children.get(normalizer.normalize(raw));
                if (child == null) {
                    break;
                }
                node = child;
                j++;
                if (node.word != null && (!node.requireBoundary || hasLatinBoundary(text, i, j))) {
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

    /** 命中区间 [begin, end) 两侧是否为词边界（非 ASCII 字母数字）。 */
    private static boolean hasLatinBoundary(String text, int begin, int end) {
        boolean leftOk = begin == 0 || !isAsciiAlnum(text.charAt(begin - 1));
        boolean rightOk = end >= text.length() || !isAsciiAlnum(text.charAt(end));
        return leftOk && rightOk;
    }

    private static boolean isPureAsciiAlnum(String word) {
        for (int i = 0; i < word.length(); i++) {
            if (!isAsciiAlnum(word.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAsciiAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    /** DFA 节点：子节点 + 是否为词尾。 */
    private static final class Node {
        final Map<Character, Node> children = new HashMap<>();
        String word;
        String replacement;
        /** 纯拉丁/数字短词命中时要求两侧词边界（防 "smoke" 撞 "SM"）。 */
        boolean requireBoundary;
    }
}
