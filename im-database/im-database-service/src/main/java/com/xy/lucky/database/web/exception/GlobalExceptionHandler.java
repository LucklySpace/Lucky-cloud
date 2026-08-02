package com.xy.lucky.database.web.exception;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 数据库服务全局处理:通用异常复用 {@link AbstractGlobalExceptionHandler}(servlet 共享基类),
 * 本类只补数据库模块专属的 {@link ForbiddenException}(内部调用鉴权,须保留自带分类码),
 * 并承担返回体统一装裱({@link ResponseBodyAdvice})。
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler implements ResponseBodyAdvice<Object> {

    /**
     * 数据库模块内部调用鉴权异常:预期内,WARN 不打栈。
     * 与基类的通用 forbidden 不同,这里保留异常自带的分类码(如 DB_INNER_FORBIDDEN),不压平为通用 FORBIDDEN。
     */
    @ExceptionHandler(ForbiddenException.class)
    public Result<?> handleForbiddenException(ForbiddenException ex, HttpServletRequest request) {
        warnExpected("db-forbidden", ex.getCode(), ex.getMessage(), request);
        return Result.failed(ex.getCode(), ex.getMessage());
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
