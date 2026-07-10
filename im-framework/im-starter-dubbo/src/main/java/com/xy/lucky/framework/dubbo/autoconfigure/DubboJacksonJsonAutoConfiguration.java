package com.xy.lucky.framework.dubbo.autoconfigure;

import org.apache.dubbo.common.json.JsonUtil;
import org.apache.dubbo.common.json.impl.JacksonImpl;
import org.apache.dubbo.common.utils.JsonUtils;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

import java.lang.reflect.Method;

@AutoConfiguration
public class DubboJacksonJsonAutoConfiguration {

    @Bean
    static BeanFactoryPostProcessor dubboJacksonJsonInitializer() {
        useJacksonJsonUtil();
        return beanFactory -> useJacksonJsonUtil();
    }

    private static void useJacksonJsonUtil() {
        try {
            System.setProperty("dubbo.json-framework.prefer", "jackson");
            Method setJson = JsonUtils.class.getDeclaredMethod("setJson", JsonUtil.class);
            setJson.setAccessible(true);
            setJson.invoke(null, new JacksonImpl());
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Failed to configure Dubbo JSON framework as Jackson.", ex);
        }
    }
}
