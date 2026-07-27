package com.xy.lucky.system.framework.config;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import javax.sql.DataSource;

@Configuration
@MapperScan(
        basePackages = {
                "com.xy.lucky.system.function.user.mapper",
                "com.xy.lucky.system.function.relationship.mapper",
                "com.xy.lucky.system.function.group.mapper",
                "com.xy.lucky.system.function.message.mapper",
                "com.xy.lucky.system.function.notice.mapper",
                "com.xy.lucky.system.function.content.mapper",
                "com.xy.lucky.system.function.security.mapper",
                "com.xy.lucky.system.function.sticker.mapper",
                "com.xy.lucky.system.function.call.mapper",
                "com.xy.lucky.system.function.leaf.mapper",
                "com.xy.lucky.system.function.oss.mapper",
                "com.xy.lucky.system.function.livekit.mapper",
                "com.xy.lucky.system.function.risk.mapper",
                "com.xy.lucky.system.function.review.mapper",
                "com.xy.lucky.system.function.release.mapper",
                "com.xy.lucky.system.function.i18n.mapper",
                "com.xy.lucky.system.function.push.mapper",
                "com.xy.lucky.system.function.imconfig.mapper"
        },
        sqlSessionFactoryRef = "imSqlSessionFactory",
        sqlSessionTemplateRef = "imSqlSessionTemplate"
)
public class ImDataSourceConfig {

    @Bean(name = "imDataSourceProperties")
    @ConfigurationProperties(prefix = "spring.datasource.im")
    public DataSourceProperties imDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "imDataSource")
    @ConfigurationProperties(prefix = "spring.datasource.im.hikari")
    public DataSource imDataSource(@Qualifier("imDataSourceProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
    }

    @Bean(name = "imSqlSessionFactory")
    public SqlSessionFactory imSqlSessionFactory(
            @Qualifier("imDataSource") DataSource dataSource,
            MybatisPlusInterceptor mybatisPlusInterceptor,
            MetaObjectHandler metaObjectHandler
    ) throws Exception {
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setPlugins(mybatisPlusInterceptor);
        factoryBean.setGlobalConfig(globalConfig(metaObjectHandler));
        factoryBean.setConfiguration(mybatisConfiguration());
        factoryBean.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath*:mapper/im/**/*.xml"));
        return factoryBean.getObject();
    }

    @Bean(name = "imSqlSessionTemplate")
    public SqlSessionTemplate imSqlSessionTemplate(@Qualifier("imSqlSessionFactory") SqlSessionFactory sqlSessionFactory) {
        return new SqlSessionTemplate(sqlSessionFactory);
    }

    @Bean(name = "imTransactionManager")
    public DataSourceTransactionManager imTransactionManager(@Qualifier("imDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    private GlobalConfig globalConfig(MetaObjectHandler metaObjectHandler) {
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setMetaObjectHandler(metaObjectHandler);
        return globalConfig;
    }

    private MybatisConfiguration mybatisConfiguration() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        return configuration;
    }
}
