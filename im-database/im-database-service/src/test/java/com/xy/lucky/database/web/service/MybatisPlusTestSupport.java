package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;

/**
 * 纯单测（无 Spring/无库）下测 MyBatis-Plus ServiceImpl 的支撑：
 * Lambda 条件构造器依赖实体 TableInfo 缓存（Spring 启动时才注册），须手动注册；
 * 断言只看 Wrapper 生成的 SQL 片段与参数（{@code getSqlSegment()/getParamNameValuePairs()}），不真的连库。
 */
final class MybatisPlusTestSupport {

    private MybatisPlusTestSupport() {
    }

    static void initTableInfo(Class<?>... entities) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> entity : entities) {
            TableInfoHelper.initTableInfo(assistant, entity);
        }
    }

    /** 把 Wrapper 里的 #{ew.paramNameValuePairs.MPGENVALn} 占位替换成实际参数值，便于按可读 SQL 断言。 */
    static String renderedSql(AbstractWrapper<?, ?, ?> wrapper) {
        String sql = wrapper.getSqlSegment();
        for (var e : wrapper.getParamNameValuePairs().entrySet()) {
            sql = sql.replace("#{ew.paramNameValuePairs." + e.getKey() + "}", String.valueOf(e.getValue()));
        }
        return sql;
    }
}
