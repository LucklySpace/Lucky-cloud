package com.xy.lucky.auth.exception;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 跳过统一响应封装注解
 *
 * <p>标注在类或方法上，表示该控制器方法的返回值不会被 {@code GlobalExceptionHandler}
 * 的 {@code ResponseBodyAdvice} 统一包装成 {@code Result<T>}，直接将原始返回值序列化输出。
 *
 * <p>适用场景：文件下载、SSE 流式响应、第三方协议回调等需要原始格式输出的接口。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ResponseNotIntercept {
    String value() default "";
}
