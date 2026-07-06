package com.xy.lucky.rpc.api.leaf;

import com.xy.lucky.core.model.IMetaId;

import java.util.List;

/**
 * 分布式 ID 生成 Dubbo 接口。
 */
public interface ImIdDubboService {

    /**
     * 根据策略类型和业务标识生成单个 ID。
     *
     * @param type snowflake | redis | uid | uuid
     * @param key  业务标识，用于号段隔离
     */
    IMetaId generateId(String type, String key);

    /**
     * 批量生成 ID。
     *
     * @param count 生成数量，1 ~ 1000
     */
    List<IMetaId> generateIds(String type, String key, Integer count);

    /**
     * 生成 ID 并按目标类型转换。
     */
    default <T> T getId(String type, String key, Class<T> targetType) {
        return IdMetaIds.convert(generateId(type, key), targetType);
    }
}
