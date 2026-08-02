package com.xy.lucky.translation.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * im-translation 全局异常处理:通用异常(业务/校验/权限/兜底)逻辑全部复用
 * {@link AbstractGlobalExceptionHandler}(servlet 共享基类)。
 *
 * <p>本模块无翻译专属自定义异常(供应商限流/不支持语种等在 facade 内以 {@code IllegalState}/
 * {@code IllegalArgument} 表达,由基类兜底归 scope=unknown/validation),故为空壳;后续如新增专属异常,
 * 在此补 {@code @ExceptionHandler} 并调用基类 {@code warnExpected}/{@code errorUnexpected} 即可。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler {
}
