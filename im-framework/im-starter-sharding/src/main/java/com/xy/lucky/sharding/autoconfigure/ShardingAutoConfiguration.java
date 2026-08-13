package com.xy.lucky.sharding.autoconfigure;

import com.xy.lucky.sharding.ShardingAlgorithmCatalog;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(name = "org.apache.shardingsphere.driver.ShardingSphereDriver")
public class ShardingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    ShardingAlgorithmCatalog shardingAlgorithmCatalog() {
        return new ShardingAlgorithmCatalog();
    }
}
