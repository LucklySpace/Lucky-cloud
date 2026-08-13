package com.xy.lucky.transaction.autoconfigure;

import com.xy.lucky.transaction.DistributedTransactionExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class DistributedTransactionAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DistributedTransactionAutoConfiguration.class));

    @Test
    void registersProgrammaticBoundaryAndHonorsSeataSwitch() {
        contextRunner.run(context -> assertThat(context)
                .hasSingleBean(DistributedTransactionExecutor.class));
        contextRunner.withPropertyValues("seata.enabled=false")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(DistributedTransactionExecutor.class));
    }
}
