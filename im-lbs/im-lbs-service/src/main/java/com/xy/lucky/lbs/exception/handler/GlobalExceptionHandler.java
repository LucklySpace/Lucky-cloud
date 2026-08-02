package com.xy.lucky.lbs.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.lbs.exception.LbsException;
import com.xy.lucky.lbs.exception.ResponseNotIntercept;
import jakarta.servlet.http.HttpServletRequest;
import lombok.SneakyThrows;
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
 * im-lbs 全局处理:通用异常逻辑复用 {@link AbstractGlobalExceptionHandler}(servlet 共享基类),
 * 本类只补 LBS 专属的 {@link LbsException} 细化(scope=lbs),并承担返回体统一装裱({@link ResponseBodyAdvice})。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler implements ResponseBodyAdvice<Object> {

    /** LBS 业务异常:预期内,细化 scope=lbs 便于定位(LbsException 亦为 GlobalException,不细化则归 scope=global)。 */
    @ExceptionHandler(LbsException.class)
    public Result<?> handle(LbsException ex, HttpServletRequest request) {
        warnExpected("lbs", ex.getCode(), ex.getMessage(), request);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        // 判断方法或类上是否存在 @ResponseNotIntercept 注解
        if (returnType.getDeclaringClass().isAnnotationPresent(ResponseNotIntercept.class) ||
                returnType.getMethod().isAnnotationPresent(ResponseNotIntercept.class)) {
            return false;
        }
        return true;
    }

    /**
     * string 返回值序列化异常规避:非 Result 结果统一装裱为 Result.success。
     */
    @SneakyThrows
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof Result) {
            return body;
        }
        return Result.success(body);
    }

}
