package com.xy.lucky.message.service.impl;

import com.xy.lucky.message.ImMessageApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 回归测试：im-message 不直连数据库（数据操作全部通过 Dubbo 远程调用 im-database），
 * 启动时已排除 {@code DataSourceAutoConfiguration}，容器内没有 TransactionManager。
 *
 * <p>若服务方法误加 {@code @Transactional}，调用时会抛
 * {@code NoSuchBeanDefinitionException: No qualifying bean of type 'TransactionManager'}，
 * 导致上行消息（如单聊）处理整体失败。此测试作为回归防线，确保：
 * <ol>
 *   <li>{@link MessageServiceImpl} 的任何方法或类上都不带 {@code @Transactional}；</li>
 *   <li>启动类 {@link ImMessageApplication} 不启用 {@code @EnableTransactionManagement}。</li>
 * </ol>
 */
class MessageServiceTransactionalIsolationTest {

    @Test
    @DisplayName("MessageServiceImpl 不应存在任何 @Transactional 方法或类注解")
    void messageServiceShouldNotUseTransactional() {
        assertFalse(
                MessageServiceImpl.class.isAnnotationPresent(Transactional.class),
                "MessageServiceImpl 类上不应有 @Transactional（本服务无本地事务管理器）"
        );

        List<String> offending = Arrays.stream(MessageServiceImpl.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Transactional.class))
                .map(Method::getName)
                .collect(Collectors.toList());

        assertTrue(
                offending.isEmpty(),
                "以下方法误加了 @Transactional，会因缺少 TransactionManager 导致消息处理失败: " + offending
        );
    }

    @Test
    @DisplayName("启动类不应启用 @EnableTransactionManagement")
    void applicationShouldNotEnableTransactionManagement() {
        assertFalse(
                ImMessageApplication.class.isAnnotationPresent(EnableTransactionManagement.class),
                "ImMessageApplication 不应启用事务管理（无数据源/事务管理器，数据走 Dubbo 远程调用）"
        );
    }
}
