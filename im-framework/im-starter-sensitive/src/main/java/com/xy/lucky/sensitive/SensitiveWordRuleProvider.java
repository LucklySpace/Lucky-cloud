package com.xy.lucky.sensitive;

import java.util.Collection;

/** 提供带匹配方式和替换策略的全量敏感词规则。加载失败应抛出异常，由过滤器保留旧快照。 */
@FunctionalInterface
public interface SensitiveWordRuleProvider {

    Collection<SensitiveWordRule> loadRules();
}
