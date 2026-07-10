package com.xy.lucky.database.web.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.xy.lucky.database.web.utils.DateTimeUtils;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MybatisPlusConfig implements MetaObjectHandler {

    @Value("${lucky.im.database.sql-log.enabled:false}")
    private boolean sqlLogEnabled;

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        if (sqlLogEnabled) {
            interceptor.addInnerInterceptor(new MybatisPlusSqlLogger());
        }
        // 乐观锁插件
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        return interceptor;
    }

    @Override
    public void insertFill(MetaObject metaObject) {
        setFieldValByName("shardKey", 0L, metaObject);
        setFieldValByName("creator", "", metaObject);
        setFieldValByName("updater", "", metaObject);
        setFieldValByName("createTime", DateTimeUtils.getUtcLocalDateTime(), metaObject);
        setFieldValByName("updateTime", DateTimeUtils.getUtcLocalDateTime(), metaObject);
        setFieldValByName("deleted", false, metaObject);
        setFieldValByName("version", 0, metaObject);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        setFieldValByName("updateTime", DateTimeUtils.getUtcLocalDateTime(), metaObject);
        // updater 为 NOT NULL：内部/RPC 更新无用户上下文时兜底为 system，避免 updateById 部分更新写入 null 违反约束
        Object updater = getFieldValByName("updater", metaObject);
        if (updater == null || String.valueOf(updater).isEmpty()) {
            setFieldValByName("updater", "system", metaObject);
        }
    }

}
