package com.xy.lucky.resilience;

/**
 * 允许抛出受检异常的调用函数。
 *
 * @param <T> 调用结果类型
 */
@FunctionalInterface
public interface ThrowingSupplier<T> {

    T get() throws Exception;
}
