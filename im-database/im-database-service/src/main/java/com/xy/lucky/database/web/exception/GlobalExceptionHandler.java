package com.xy.lucky.database.web.exception;

import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.validation.BindException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 数据库服务全局异常处理器
 * 处理数据库服务中的各种异常，统一返回格式
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.xy.lucky.database")
public class GlobalExceptionHandler implements ResponseBodyAdvice<Object> {

    /**
     * 处理访问权限异常
     *
     * @param ex ForbiddenException异常实例
     * @return 统一响应结果
     */
    @ExceptionHandler(ForbiddenException.class)
    public Result<?> handleForbiddenException(ForbiddenException ex) {
        log.warn("ForbiddenException[{}]: {}", ex.getCode(), ex.getMessage());
        // 保留异常自带的分类码（如 DB_INNER_FORBIDDEN），不再压平为通用 FORBIDDEN
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<?> handleMissingParam(MissingServletRequestParameterException ex) {
        log.error("Missing Parameter: {}", ex.getMessage());
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, ex.getMessage());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<?> handleConstraintViolation(ConstraintViolationException ex) {
        String msg = ex.getConstraintViolations().stream()
                .map(v -> {
                    String path = v.getPropertyPath().toString();
                    String name = path.substring(path.lastIndexOf('.') + 1);
                    return name + ": " + v.getMessage();
                })
                .collect(java.util.stream.Collectors.joining(", "));
        log.error("Constraint Violation: {}", msg);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, msg);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<?> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.error("Type Mismatch: {}", ex.getMessage());
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, "参数: " + ex.getName() + " 类型错误");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<?> handleMethodArgNotValid(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(java.util.stream.Collectors.joining(", "));
        log.error("MethodArgumentNotValid: {}", msg);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, msg);
    }

    @ExceptionHandler(BindException.class)
    public Result<?> handleBind(BindException ex) {
        String msg = ex.getAllErrors().stream()
                .map(ObjectError::getDefaultMessage)
                .collect(java.util.stream.Collectors.joining("; "));
        log.error("BindException: {}", msg);
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, msg);
    }

    /**
     * 处理通用异常
     *
     * @param ex Exception异常实例
     * @return 统一响应结果
     */
    @ExceptionHandler(Exception.class)
    public Result<?> handleGeneralException(Exception ex) {
        log.error("Unhandled exception: {}", ex.getMessage(), ex);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    /**
     * 数据库模块统一输出 Result 结构，避免跨模块联调时同时出现裸对象与包装对象两种协议。
     */
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof Result) {
            return body;
        }
        Result<?> wrapped = Result.success(body);
        if (body instanceof String) {
            return JacksonUtils.toJSONString(wrapped);
        }
        return wrapped;
    }
}
