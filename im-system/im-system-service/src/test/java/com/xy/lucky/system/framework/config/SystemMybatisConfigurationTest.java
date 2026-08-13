package com.xy.lucky.system.framework.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.xy.lucky.mybatis.autoconfigure.LuckyMybatisAutoConfiguration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class SystemMybatisConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(LuckyMybatisAutoConfiguration.class))
            .withUserConfiguration(
                    MybatisPlusConfig.class,
                    SystemDataSourceConfig.class,
                    ImDataSourceConfig.class
            )
            .withPropertyValues(
                    "spring.datasource.system.url=jdbc:postgresql://127.0.0.1:5432/im-system",
                    "spring.datasource.system.username=test",
                    "spring.datasource.system.password=test",
                    "spring.datasource.im.url=jdbc:postgresql://127.0.0.1:5432/im-core",
                    "spring.datasource.im.username=test",
                    "spring.datasource.im.password=test"
            );

    @Test
    void providesSharedInterceptorForBothSqlSessionFactories() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(MybatisPlusInterceptor.class);
            assertThat(context).getBeans(SqlSessionFactory.class)
                    .containsKeys("systemSqlSessionFactory", "imSqlSessionFactory")
                    .hasSize(2);
        });
    }
}
