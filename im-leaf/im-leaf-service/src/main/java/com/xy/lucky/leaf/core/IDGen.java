package com.xy.lucky.leaf.core;

import com.xy.lucky.core.model.IMetaId;
import reactor.core.publisher.Mono;

/**
 * ID 生成器标准接口。
 * <p>
 * 实现类应在依赖注入完成后通过 {@code @PostConstruct} 完成初始化。
 */
public interface IDGen {

    /**
     * 异步获取唯一 ID。
     */
    Mono<IMetaId> get(String key);

    /**
     * 同步获取唯一 ID。
     */
    IMetaId getId(String key);
}
