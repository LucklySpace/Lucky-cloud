package com.xy.lucky.leaf.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * im-leaf 全局异常处理:通用异常复用 {@link AbstractGlobalExceptionHandler}(reactive 共享基类),
 * 本类只保留发号服务专属的非法参数/状态处理。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky.leaf")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler {

    /** 非法入参(策略类型/数量等):预期内,WARN 不打栈。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public Result<?> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        warnExpected("validation", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, ex.getMessage());
    }

    /** 发号内部状态异常:意外,ERROR 带栈。 */
    @ExceptionHandler(IllegalStateException.class)
    public Result<?> handleIllegalState(IllegalStateException ex, HttpServletRequest request) {
        errorUnexpected("id-generate", ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex, request);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex.getMessage());
    }
}
