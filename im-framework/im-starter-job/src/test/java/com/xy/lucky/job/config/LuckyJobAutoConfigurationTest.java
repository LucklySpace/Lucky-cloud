package com.xy.lucky.job.config;

import com.xy.lucky.job.annotation.LuckyJob;
import com.xy.lucky.job.core.JobAdminClient;
import com.xy.lucky.job.core.JobExecutorController;
import com.xy.lucky.job.core.JobRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class LuckyJobAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(LuckyJobAutoConfiguration.class))
            .withPropertyValues(
                    "lucky.job.enabled=true",
                    "spring.application.name=starter-contract-test");

    @Test
    void registersJobInfrastructureFromAutoConfigurationImports() {
        contextRunner.withUserConfiguration(SampleJobConfiguration.class).run(context -> {
            assertThat(context).hasSingleBean(JobRegistry.class);
            assertThat(context).hasSingleBean(JobExecutorController.class);
            assertThat(context).hasSingleBean(JobAdminClient.class);
            assertThat(context.getBean(JobRegistry.class).getJobHandler("sampleJob")).isNotNull();
        });
    }

    @Test
    void backsOffWhenDisabled() {
        contextRunner.withPropertyValues("lucky.job.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(JobRegistry.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class SampleJobConfiguration {

        @Bean
        SampleJobs sampleJobs() {
            return new SampleJobs();
        }
    }

    static class SampleJobs {

        @LuckyJob("sampleJob")
        void run() {
        }
    }
}
