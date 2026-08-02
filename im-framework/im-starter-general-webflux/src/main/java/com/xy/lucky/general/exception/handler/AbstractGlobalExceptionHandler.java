package com.xy.lucky.general.exception.handler;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.exception.ForbiddenException;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;

import java.nio.file.AccessDeniedException;
import java.rmi.ServerException;
import java.util.stream.Collectors;

/**
 * WebFlux 全局异常处理的<b>共享基类</b>(reactive 栈)。各服务只需声明一个空的
 * {@code @RestControllerAdvice} 子类继承本类即可复用全部处理逻辑——Spring 沿类层次识别继承来的
 * {@link ExceptionHandler} 方法。子类可再加模块专属 {@code @ExceptionHandler} 覆盖/补充。
 *
 * <p><b>统一约定</b>(与 servlet 基类、接口日志一致,便于 grep 定位):
 * <ul>
 *   <li>格式:{@code event=exception scope=<域> code=<码> path=<请求路径> reason=<原因>};
 *       {@code service}/{@code traceId} 由 logback pattern 从 MDC 自动带出,无需重复。</li>
 *   <li>分级:预期异常(业务/校验/权限)记 <b>WARN 且不打栈</b>(避免噪音);
 *       意外异常(空指针/服务/未知)记 <b>ERROR 并打全栈</b>。</li>
 * </ul>
 * 本类<b>刻意不加</b> {@code @RestControllerAdvice}/{@code @Component},避免被 {@code @ComponentScan}
 * 当作 advice 重复注册。
 *
 * @author dense
 */
@Slf4j
public abstract class AbstractGlobalExceptionHandler {

    /** 业务异常:预期内、由业务码承载语义,WARN 不打栈。 */
    @ExceptionHandler(BusinessException.class)
    public Result<?> handle(BusinessException ex, ServerWebExchange exchange) {
        warnExpected("business", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(GlobalException.class)
    public Result<?> handle(GlobalException ex, ServerWebExchange exchange) {
        warnExpected("global", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 请求体/表单校验失败(@Valid)。 */
    @ExceptionHandler(WebExchangeBindException.class)
    public Result<?> handle(WebExchangeBindException ex, ServerWebExchange exchange) {
        String reason = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        warnExpected("validation", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), reason, exchange);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, reason);
    }

    /** PathVariable / RequestParam 约束校验失败。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<?> handle(ConstraintViolationException ex, ServerWebExchange exchange) {
        warnExpected("validation", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), ex.getMessage(), exchange);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, ex.getMessage());
    }

    /** 禁止访问。 */
    @ExceptionHandler(ForbiddenException.class)
    public Result<?> handle(ForbiddenException ex, ServerWebExchange exchange) {
        warnExpected("forbidden", ResultCode.FORBIDDEN.getCode(), ex.getMessage(), exchange);
        return Result.failed(ResultCode.FORBIDDEN);
    }

    /** 权限不足。 */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<?> handle(AccessDeniedException ex, ServerWebExchange exchange) {
        warnExpected("access-denied", ResultCode.NO_PERMISSION.getCode(), ex.getMessage(), exchange);
        return Result.failed(ResultCode.NO_PERMISSION);
    }

    /** 请求体过大。 */
    @ExceptionHandler(DataBufferLimitException.class)
    public Result<?> handle(DataBufferLimitException ex, ServerWebExchange exchange) {
        warnExpected("payload-too-large", ResultCode.REQUEST_DATA_TOO_LARGE.getCode(), ex.getMessage(), exchange);
        return Result.failed(ResultCode.REQUEST_DATA_TOO_LARGE);
    }

    /** 空指针:意外,ERROR 带栈。 */
    @ExceptionHandler(NullPointerException.class)
    public Result<?> handle(NullPointerException ex, ServerWebExchange exchange) {
        errorUnexpected("null-pointer", ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex, exchange);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    /** 服务异常:意外,ERROR 带栈。 */
    @ExceptionHandler(ServerException.class)
    public Result<?> handle(ServerException ex, ServerWebExchange exchange) {
        errorUnexpected("server", ResultCode.SERVICE_EXCEPTION.getCode(), ex, exchange);
        return Result.failed(ResultCode.SERVICE_EXCEPTION);
    }

    /** 兜底:未知异常,ERROR 带栈。 */
    @ExceptionHandler(Exception.class)
    public Result<?> handle(Exception ex, ServerWebExchange exchange) {
        errorUnexpected("unknown", ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex, exchange);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    /** 预期异常统一记 WARN(不打栈)。 */
    protected void warnExpected(String scope, Object code, String reason, ServerWebExchange exchange) {
        log.warn("event=exception scope={} code={} path={} reason={}", scope, code, path(exchange), reason);
    }

    /** 意外异常统一记 ERROR(带全栈)。 */
    protected void errorUnexpected(String scope, Object code, Throwable ex, ServerWebExchange exchange) {
        log.error("event=exception scope={} code={} path={} reason={}", scope, code, path(exchange), ex.getMessage(), ex);
    }

    private String path(ServerWebExchange exchange) {
        return exchange == null ? "-" : exchange.getRequest().getPath().value();
    }
}
