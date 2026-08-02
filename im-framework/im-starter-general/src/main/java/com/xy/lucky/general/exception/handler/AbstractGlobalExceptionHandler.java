package com.xy.lucky.general.exception.handler;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.exception.ForbiddenException;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.nio.file.AccessDeniedException;
import java.rmi.ServerException;
import java.util.stream.Collectors;

/**
 * Servlet(Spring MVC) 全局异常处理的<b>共享基类</b>。各服务只需声明一个空的
 * {@code @RestControllerAdvice} 子类继承本类即可复用全部处理逻辑;子类可再加模块专属
 * {@code @ExceptionHandler}(如文件、上传等)覆盖或补充。
 *
 * <p><b>统一约定</b>(与 reactive 基类、接口日志一致,便于 grep 定位):
 * <ul>
 *   <li>格式:{@code event=exception scope=<域> code=<码> path=<请求路径> reason=<原因>};
 *       {@code service}/{@code traceId} 由 logback pattern 从 MDC 自动带出。</li>
 *   <li>分级:预期异常(业务/校验/权限)记 <b>WARN 不打栈</b>;意外异常记 <b>ERROR 带全栈</b>。</li>
 * </ul>
 * 本类<b>刻意不加</b> {@code @RestControllerAdvice}/{@code @Component},避免被 {@code @ComponentScan}
 * 当作 advice 重复注册。
 *
 * @author dense
 */
@Slf4j
public abstract class AbstractGlobalExceptionHandler {

    /** 业务异常:预期内,WARN 不打栈。 */
    @ExceptionHandler(BusinessException.class)
    public Result<?> handle(BusinessException ex, HttpServletRequest request) {
        warnExpected("business", ex.getCode(), ex.getMessage(), request);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(GlobalException.class)
    public Result<?> handle(GlobalException ex, HttpServletRequest request) {
        warnExpected("global", ex.getCode(), ex.getMessage(), request);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 请求体校验失败(@RequestBody @Valid)。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<?> handle(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String reason = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        warnExpected("validation", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), reason, request);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, reason);
    }

    /** 表单校验失败(@ModelAttribute)。 */
    @ExceptionHandler(BindException.class)
    public Result<?> handle(BindException ex, HttpServletRequest request) {
        String reason = ex.getAllErrors().stream()
                .map(ObjectError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        warnExpected("validation", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), reason, request);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, reason);
    }

    /** PathVariable / RequestParam 约束校验失败。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<?> handle(ConstraintViolationException ex, HttpServletRequest request) {
        String reason = ex.getConstraintViolations().stream()
                .map(v -> {
                    String p = v.getPropertyPath().toString();
                    return p.substring(p.lastIndexOf('.') + 1) + ": " + v.getMessage();
                })
                .collect(Collectors.joining(", "));
        warnExpected("validation", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), reason, request);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, reason);
    }

    /** 缺失必填参数。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<?> handle(MissingServletRequestParameterException ex, HttpServletRequest request) {
        warnExpected("missing-parameter", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, ex.getMessage());
    }

    /** 参数类型不匹配。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<?> handle(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        warnExpected("type-mismatch", ResultCode.AUTH_VALIDATION_INCOMPLETE.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, "参数: " + ex.getName() + " 类型错误");
    }

    /** 禁止访问。 */
    @ExceptionHandler(ForbiddenException.class)
    public Result<?> handle(ForbiddenException ex, HttpServletRequest request) {
        warnExpected("forbidden", ResultCode.FORBIDDEN.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.FORBIDDEN);
    }

    /** 权限不足。 */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<?> handle(AccessDeniedException ex, HttpServletRequest request) {
        warnExpected("access-denied", ResultCode.NO_PERMISSION.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.NO_PERMISSION);
    }

    /** 上传大小超限。 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<?> handle(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        warnExpected("max-upload-size", ResultCode.REQUEST_DATA_TOO_LARGE.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.REQUEST_DATA_TOO_LARGE);
    }

    /** 空指针:意外,ERROR 带栈。 */
    @ExceptionHandler(NullPointerException.class)
    public Result<?> handle(NullPointerException ex, HttpServletRequest request) {
        errorUnexpected("null-pointer", ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex, request);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    /** 服务异常:意外,ERROR 带栈。 */
    @ExceptionHandler(ServerException.class)
    public Result<?> handle(ServerException ex, HttpServletRequest request) {
        errorUnexpected("server", ResultCode.SERVICE_EXCEPTION.getCode(), ex, request);
        return Result.failed(ResultCode.SERVICE_EXCEPTION);
    }

    /** 兜底:未知异常,ERROR 带栈。 */
    @ExceptionHandler(Exception.class)
    public Result<?> handle(Exception ex, HttpServletRequest request) {
        errorUnexpected("unknown", ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex, request);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    /** 预期异常统一记 WARN(不打栈)。 */
    protected void warnExpected(String scope, Object code, String reason, HttpServletRequest request) {
        log.warn("event=exception scope={} code={} path={} reason={}", scope, code, path(request), reason);
    }

    /** 意外异常统一记 ERROR(带全栈)。 */
    protected void errorUnexpected(String scope, Object code, Throwable ex, HttpServletRequest request) {
        log.error("event=exception scope={} code={} path={} reason={}", scope, code, path(request), ex.getMessage(), ex);
    }

    private String path(HttpServletRequest request) {
        return request == null ? "-" : request.getRequestURI();
    }
}
