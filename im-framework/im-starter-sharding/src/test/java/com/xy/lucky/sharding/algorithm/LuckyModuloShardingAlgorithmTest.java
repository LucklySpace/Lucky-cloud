package com.xy.lucky.sharding.algorithm;

import org.apache.shardingsphere.infra.datanode.DataNodeInfo;
import org.apache.shardingsphere.sharding.api.sharding.standard.PreciseShardingValue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class LuckyModuloShardingAlgorithmTest {

    private static final DataNodeInfo DATA_NODE_INFO = new DataNodeInfo("ds_", 1, '0');

    @Test
    void numericKeysUseSortedTargetModuloWithoutMinValueOverflow() {
        LuckyModuloShardingAlgorithm algorithm = new LuckyModuloShardingAlgorithm();
        List<String> targets = List.of("ds_2", "ds_0", "ds_1");

        assertThat(route(algorithm, targets, 4L)).isEqualTo("ds_1");
        assertThat(route(algorithm, targets, Long.MIN_VALUE)).isIn(targets);
    }

    @Test
    void saltProvidesStableDomainSeparation() {
        LuckyModuloShardingAlgorithm algorithm = new LuckyModuloShardingAlgorithm();
        Properties properties = new Properties();
        properties.setProperty("salt", "message:");
        algorithm.init(properties);

        String first = route(algorithm, List.of("message_0", "message_1", "message_2"), "user-42");
        String second = route(algorithm, List.of("message_2", "message_0", "message_1"), "user-42");
        assertThat(first).isEqualTo(second);
    }

    private static String route(
            LuckyModuloShardingAlgorithm algorithm, List<String> targets, Comparable<?> value) {
        PreciseShardingValue<Comparable<?>> shardingValue = new PreciseShardingValue<>(
                "message", "user_id", DATA_NODE_INFO, value);
        return algorithm.doSharding(targets, shardingValue);
    }
}
