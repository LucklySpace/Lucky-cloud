package com.xy.lucky.sensitive;

import java.util.List;
import java.util.Set;

/**
 * 敏感词过滤器：检测 / 提取 / 脱敏。线程安全，词库可热更新。
 * <p>
 * 只负责「识别与替换」，是否拦截、如何处置由调用方按业务决定（如 im-message 选择替换、im-system 选择校验）。
 */
public interface SensitiveWordFilter {

    /** 文本是否命中任一敏感词。空文本 / 空词库返回 false。 */
    boolean contains(String text);

    /** 按最长匹配、非重叠返回全部命中（顺序即出现顺序）。 */
    List<SensitiveMatch> matchAll(String text);

    /** 命中的去重词集合。 */
    Set<String> matchedWords(String text);

    /** 将命中片段替换为掩码字符，返回脱敏文本；无命中原样返回。 */
    String filter(String text);

    /** 当前词库词条数（用于监控 / 自检）。 */
    int size();

    /** 重新从词源加载并原子替换词库；失败保留旧词库，不抛出。 */
    void refresh();
}
