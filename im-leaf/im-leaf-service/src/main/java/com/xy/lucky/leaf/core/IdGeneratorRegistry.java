package com.xy.lucky.leaf.core;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

/**
 * 策略注册表：集中管理各 ID 生成器实例，避免散落的手动注册逻辑。
 */
@Slf4j
@Component
public class IdGeneratorRegistry {

    private final Map<IdStrategyType, IDGen> generators;

    public IdGeneratorRegistry(
            @Qualifier("snowflakeIDGen") IDGen snowflakeGen,
            @Qualifier("redisSegmentIDGen") IDGen redisGen,
            @Qualifier("uidIDGen") IDGen uidGen,
            @Qualifier("uuidIDGen") IDGen uuidGen) {

        Map<IdStrategyType, IDGen> map = new EnumMap<>(IdStrategyType.class);
        map.put(IdStrategyType.SNOWFLAKE, snowflakeGen);
        map.put(IdStrategyType.REDIS_SEGMENT, redisGen);
        map.put(IdStrategyType.UID, uidGen);
        map.put(IdStrategyType.UUID, uuidGen);
        this.generators = Map.copyOf(map);

        log.info("Registered ID generators: {}", generators.keySet());
    }

    public IDGen require(IdStrategyType type) {
        IDGen generator = generators.get(type);
        if (generator == null) {
            throw new GlobalException(ResultCode.LEAF_STRATEGY_NOT_FOUND, "未注册的发号策略: " + type);
        }
        return generator;
    }

    public IDGen require(String typeCode) {
        return require(IdStrategyType.fromCode(typeCode));
    }
}
