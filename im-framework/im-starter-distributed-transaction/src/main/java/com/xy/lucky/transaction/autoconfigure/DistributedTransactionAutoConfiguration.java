package com.xy.lucky.transaction.autoconfigure;

import com.xy.lucky.transaction.DistributedTransactionExecutor;
import com.xy.lucky.transaction.DistributedTransactionProperties;
import org.apache.seata.tm.api.GlobalTransaction;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(GlobalTransaction.class)
@ConditionalOnProperty(prefix = "seata", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(DistributedTransactionProperties.class)
public class DistributedTransactionAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    DistributedTransactionExecutor distributedTransactionExecutor(
            DistributedTransactionProperties properties) {
        return new DistributedTransactionExecutor(properties);
    }
}
