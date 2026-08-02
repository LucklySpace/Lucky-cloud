package com.xy.lucky.oss.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.oss.exception.ResponseNotIntercept;
import jakarta.servlet.http.HttpServletRequest;
import lombok.SneakyThrows;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * im-oss 全局处理:异常逻辑复用 {@link AbstractGlobalExceptionHandler}(servlet 共享基类),
 * 本类只补 OSS 专属的 {@link FileException} 细化,并承担返回体统一装裱({@link ResponseBodyAdvice})。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler implements ResponseBodyAdvice<Object> {

    /** 文件异常:预期内,细化 scope=file 便于定位(FileException 亦为 GlobalException,不细化则归 scope=global)。 */
    @ExceptionHandler(FileException.class)
    public Result<?> handle(FileException ex, HttpServletRequest request) {
        warnExpected("file", ex.getCode(), ex.getMessage(), request);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 类/方法标注 @ResponseNotIntercept 时不装裱返回体。 */
    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return !(returnType.getDeclaringClass().isAnnotationPresent(ResponseNotIntercept.class)
                || (returnType.getMethod() != null && returnType.getMethod().isAnnotationPresent(ResponseNotIntercept.class)));
    }

    /** 将非 Result 结果统一装裱为 Result.success(Result / ResponseEntity / 流式资源除外)。 */
    @SneakyThrows
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof Result || body instanceof ResponseEntity || body instanceof InputStreamResource) {
            return body;
        }
        return Result.success(body);
    }
}
