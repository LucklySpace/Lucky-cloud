package com.xy.lucky.sharding;

import com.xy.lucky.sharding.algorithm.LuckyModuloShardingAlgorithm;

import java.util.Map;

/** Describes custom ShardingSphere SPI algorithms contributed by this starter. */
public final class ShardingAlgorithmCatalog {

    public Map<String, Class<?>> algorithms() {
        return Map.of(LuckyModuloShardingAlgorithm.TYPE, LuckyModuloShardingAlgorithm.class);
    }
}
