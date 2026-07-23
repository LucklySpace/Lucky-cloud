package com.xy.lucky.message.sensitive;

import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.SensitiveWordProvider;
import com.xy.lucky.sensitive.SensitiveWordRuleProvider;
import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;

import java.util.List;

/** 拦截策略专用类型，避免多个 SensitiveWordFilter Bean 被 @Primary 错误注入。 */
public final class BlockSensitiveWordFilter extends DfaSensitiveWordFilter {

    public BlockSensitiveWordFilter(SensitiveWordRuleProvider provider, SensitiveWordProperties properties) {
        super(provider, properties);
    }

    public BlockSensitiveWordFilter(SensitiveWordRuleProvider provider, SensitiveWordProperties properties,
                                    List<SensitiveWordProvider> whitelistProviders) {
        super(provider, properties, whitelistProviders);
    }
}
