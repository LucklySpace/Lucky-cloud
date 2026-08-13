package com.xy.lucky.job.config;

import com.xy.lucky.job.core.JobAdminClient;
import com.xy.lucky.job.core.JobExecutorController;
import com.xy.lucky.job.core.JobRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 自动配置类
 *
 * @author lucky
 */
@AutoConfiguration
@ConditionalOnClass(JobRegistry.class)
@EnableConfigurationProperties(LuckyJobProperties.class)
@ConditionalOnProperty(prefix = "lucky.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class LuckyJobAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public JobRegistry jobRegistry() {
        return new JobRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public JobExecutorController jobExecutorController(JobRegistry jobRegistry) {
        return new JobExecutorController(jobRegistry);
    }

    @Bean
    @ConditionalOnMissingBean
    public JobAdminClient jobAdminClient(LuckyJobProperties properties,
                                         Environment environment,
                                         JobRegistry jobRegistry) {
        return new JobAdminClient(properties, environment, jobRegistry);
    }
}
