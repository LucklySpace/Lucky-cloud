package com.xy.lucky.mybatis.autoconfigure;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/** MyBatis-Plus 技术插件装配；领域 {@code MetaObjectHandler} 必须由应用自行提供。 */
@AutoConfiguration(before = MybatisPlusAutoConfiguration.class)
@ConditionalOnClass(MybatisPlusInterceptor.class)
@EnableConfigurationProperties(LuckyMybatisProperties.class)
public class LuckyMybatisAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    MybatisPlusInterceptor mybatisPlusInterceptor(
            LuckyMybatisProperties properties,
            ObjectProvider<InnerInterceptor> customInterceptors) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        customInterceptors.orderedStream().forEach(interceptor::addInnerInterceptor);
        if (properties.isPaginationEnabled()) {
            PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(properties.getDatabaseType());
            pagination.setMaxLimit(properties.getMaxPageSize());
            interceptor.addInnerInterceptor(pagination);
        }
        if (properties.isOptimisticLockEnabled()) {
            interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        }
        return interceptor;
    }
}
