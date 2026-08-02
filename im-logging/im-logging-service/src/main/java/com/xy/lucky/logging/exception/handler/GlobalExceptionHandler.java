package com.xy.lucky.logging.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.logging.exception.LoggingException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ServerWebExchange;

/**
 * im-logging 全局异常处理:通用异常(业务/校验/权限/兜底)统一复用
 * {@link AbstractGlobalExceptionHandler}(reactive 共享基类),本类只保留日志服务专属的
 * {@link LoggingException} 处理。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler {

    /** 日志服务专属业务异常:预期内,WARN 不打栈。 */
    @ExceptionHandler(LoggingException.class)
    public Result<?> handle(LoggingException ex, ServerWebExchange exchange) {
        warnExpected("logging", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }
}
