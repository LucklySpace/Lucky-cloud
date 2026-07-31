package com.xy.lucky.business.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理。逻辑复用 {@link AbstractGlobalExceptionHandler}，本类只负责声明为 advice。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler {
}
