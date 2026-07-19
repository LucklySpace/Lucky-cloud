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
        // 兜底填充只能补空，不得覆盖业务显式设置的值：
        // shardKey 是分片/路由键（如 outbox 用 sessionId），被覆盖为 0 会让
        // markSent 按 (id, shardKey) 匹配不到行而静默失效，进而触发补投扫描全量二次发布。
        fillIfNull(metaObject, "shardKey", 0L);
        fillIfNull(metaObject, "creator", "");
        fillIfNull(metaObject, "updater", "");
        fillIfNull(metaObject, "createTime", DateTimeUtils.getUtcLocalDateTime());
        fillIfNull(metaObject, "updateTime", DateTimeUtils.getUtcLocalDateTime());
        fillIfNull(metaObject, "deleted", false);
        fillIfNull(metaObject, "version", 0);
    }

    private void fillIfNull(MetaObject metaObject, String fieldName, Object value) {
        if (metaObject.hasGetter(fieldName) && getFieldValByName(fieldName, metaObject) == null) {
            setFieldValByName(fieldName, value, metaObject);
        }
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
