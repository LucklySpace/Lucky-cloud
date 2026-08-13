package com.xy.lucky.sharding.autoconfigure;

import com.xy.lucky.sharding.ShardingAlgorithmCatalog;
import com.xy.lucky.sharding.algorithm.LuckyModuloShardingAlgorithm;
import org.apache.shardingsphere.sharding.spi.ShardingAlgorithm;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.ServiceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class ShardingAutoConfigurationTest {

    @Test
    void registersCatalogAndPublishesAlgorithmThroughSpi() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ShardingAutoConfiguration.class))
                .run(context -> assertThat(context).hasSingleBean(ShardingAlgorithmCatalog.class));

        assertThat(ServiceLoader.load(ShardingAlgorithm.class))
                .anyMatch(algorithm -> algorithm instanceof LuckyModuloShardingAlgorithm
                        && LuckyModuloShardingAlgorithm.TYPE.equals(algorithm.getType()));
    }
}
