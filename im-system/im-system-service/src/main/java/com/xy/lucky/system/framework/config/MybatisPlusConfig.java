package com.xy.lucky.system.framework.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

@Configuration
public class MybatisPlusConfig implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        setFieldValByName("shardKey", 0L, metaObject);
        setFieldValByName("creator", "", metaObject);
        setFieldValByName("updater", "", metaObject);
        setFieldValByName("createTime", LocalDateTime.now(), metaObject);
        setFieldValByName("updateTime", LocalDateTime.now(), metaObject);
        setFieldValByName("deleted", false, metaObject);
        setFieldValByName("version", 0, metaObject);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        setFieldValByName("updateTime", LocalDateTime.now(), metaObject);
        Object updater = getFieldValByName("updater", metaObject);
        if (updater == null || String.valueOf(updater).isEmpty()) {
            setFieldValByName("updater", "system", metaObject);
        }
    }
}
