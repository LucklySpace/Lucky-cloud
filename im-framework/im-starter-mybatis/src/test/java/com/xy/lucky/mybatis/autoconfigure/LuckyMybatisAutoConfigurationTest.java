package com.xy.lucky.mybatis.autoconfigure;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class LuckyMybatisAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(LuckyMybatisAutoConfiguration.class));

    @Test
    void configuresPaginationAndOptimisticLockByDefault() {
        contextRunner.run(context -> {
            MybatisPlusInterceptor interceptor = context.getBean(MybatisPlusInterceptor.class);
            assertThat(interceptor.getInterceptors())
                    .anyMatch(PaginationInnerInterceptor.class::isInstance)
                    .anyMatch(OptimisticLockerInnerInterceptor.class::isInstance);
        });
    }

    @Test
    void keepsUserInterceptor() {
        MybatisPlusInterceptor custom = new MybatisPlusInterceptor();
        contextRunner.withBean(MybatisPlusInterceptor.class, () -> custom)
                .run(context -> assertThat(context.getBean(MybatisPlusInterceptor.class)).isSameAs(custom));
    }
}
