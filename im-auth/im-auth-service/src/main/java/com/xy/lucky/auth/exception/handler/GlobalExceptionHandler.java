package com.xy.lucky.auth.exception.handler;

import com.xy.lucky.auth.exception.ResponseNotIntercept;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import com.xy.lucky.utils.json.JacksonUtils;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import javax.naming.SizeLimitExceededException;
import java.rmi.ServerException;

/**
 * 全局异常处理器
 *
 * <p>同时承担两个职责：
 * <ol>
 *   <li>异常拦截：将各类异常统一转换为 {@link Result} JSON 响应</li>
 *   <li>响应增强：通过 {@link ResponseBodyAdvice} 将正常返回值包装为 {@link Result} 结构</li>
 * </ol>
 *
 * <p>可通过 {@link ResponseNotIntercept} 注解在类或方法级别跳过响应包装。
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.xy.lucky.auth")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler implements ResponseBodyAdvice<Object> {

    private final MessageSource messageSource;

    public GlobalExceptionHandler(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /**
     * 处理业务认证异常（预期内的认证失败，如密码错误、Token 过期等）
     */
    @ExceptionHandler(AuthenticationFailException.class)
    public Result<?> handleAuthenticationFailException(AuthenticationFailException ex) {
        log.warn("认证失败: code={}, message={}", ex.getResultCode().getCode(), ex.getResultCode().getMessage());
        return Result.failed(ex.getResultCode());
    }

    /**
     * 处理 Spring Security 原生认证异常
     */
    @ExceptionHandler(AuthenticationException.class)
    public Result<?> handleAuthenticationException(AuthenticationException ex) {
        log.warn("认证异常: {}", ex.getMessage());
        return Result.failed(ResultCode.AUTH_AUTHENTICATION_FAILED);
    }

    /**
     * 处理 Bean Validation 参数校验失败异常
     */
    @ExceptionHandler(BindException.class)
    public Result<?> handleBindException(BindException ex) {
        String message = ex.getBindingResult().getAllErrors().get(0).getDefaultMessage();
        message = resolveMessage(message);
        log.warn("参数校验失败: {}", message);
        return Result.failed(ResultCode.BAD_REQUEST.getCode(), message);
    }

    private String resolveMessage(String message) {
        if (message == null || !message.startsWith("{") || !message.endsWith("}")) {
            return message;
        }
        String code = message.substring(1, message.length() - 1);
        return messageSource.getMessage(code, null, message, LocaleContextHolder.getLocale());
    }

    /**
     * 处理请求体超出大小限制异常
     */
    @ExceptionHandler(SizeLimitExceededException.class)
    public Result<?> handleSizeLimitExceededException(SizeLimitExceededException ex) {
        log.warn("请求数据过大: {}", ex.getMessage());
        return Result.failed(ResultCode.REQUEST_DATA_TOO_LARGE);
    }

    /**
     * 处理空指针异常（通常为代码 Bug，需关注日志）
     */
    @ExceptionHandler(NullPointerException.class)
    public Result<?> handleNullPointerException(NullPointerException ex) {
        log.error("空指针异常", ex);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    /**
     * 处理 RMI 服务端异常
     */
    @ExceptionHandler(ServerException.class)
    public Result<?> handleServerException(ServerException ex) {
        log.error("服务端异常: {}", ex.getMessage(), ex);
        return Result.failed(ResultCode.SERVICE_EXCEPTION);
    }

    /**
     * 处理权限不足异常
     */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<?> handleAccessDeniedException(AccessDeniedException ex) {
        log.warn("权限不足: {}", ex.getMessage());
        return Result.failed(ResultCode.NO_PERMISSION);
    }

    /**
     * 兜底处理所有未被上面捕获的异常
     */
    @ExceptionHandler(Exception.class)
    public Result<?> handleGeneralException(Exception ex) {
        log.error("未处理的异常: {}", ex.getMessage(), ex);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }

    // ==================== ResponseBodyAdvice ====================

    /**
     * 判断是否需要对响应体进行包装
     *
     * <p>若控制器类或方法标注了 {@link ResponseNotIntercept} 则跳过包装。
     */
    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        if (returnType.getDeclaringClass().isAnnotationPresent(ResponseNotIntercept.class)) {
            return false;
        }
        return returnType.getMethod() == null
                || !returnType.getMethod().isAnnotationPresent(ResponseNotIntercept.class);
    }

    /**
     * 将控制器返回值统一包装为 {@link Result} 结构
     *
     * <p>已是 {@link Result} 类型的直接返回；{@code String} 类型需序列化为 JSON 字符串，
     * 否则 Spring MVC 会将包装后的对象再次作为字符串处理导致格式错误。
     */
    @SneakyThrows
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
