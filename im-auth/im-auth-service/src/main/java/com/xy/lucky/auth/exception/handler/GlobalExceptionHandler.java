package com.xy.lucky.auth.exception.handler;

import com.xy.lucky.auth.exception.ResponseNotIntercept;
import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.SneakyThrows;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * im-auth 全局处理:通用异常逻辑复用 {@link AbstractGlobalExceptionHandler}(servlet 共享基类),
 * 本类只补认证域专属异常,并承担返回体统一装裱({@link ResponseBodyAdvice})。
 *
 * <p>可通过 {@link ResponseNotIntercept} 注解在类或方法级别跳过响应包装。
 *
 * <p><b>安全红线</b>:认证域异常仅记录业务码与框架级通用文案(如"验证码错误""Bad credentials"),
 * 绝不打印密码、验证码、短信码、token、密钥或手机号明文。
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler implements ResponseBodyAdvice<Object> {

    /**
     * 认证失败(密码错误、验证码错误、令牌无效、限流、异地校验票据无效等)。
     *
     * <p>预期内的安全事件,WARN 不打栈;仅记录结果码与其通用文案,不含任何凭证/手机号。
     */
    @ExceptionHandler(AuthenticationFailException.class)
    public Result<?> handle(AuthenticationFailException ex, HttpServletRequest request) {
        ResultCode code = ex.getResultCode() != null ? ex.getResultCode() : ResultCode.AUTH_AUTHENTICATION_FAILED;
        warnExpected("auth", code.getCode(), code.getMessage(), request);
        return Result.failed(code);
    }

    /**
     * Spring Security 原生认证异常。
     *
     * <p>预期内,WARN 不打栈;消息为框架级通用文案(不含凭证明文)。
     */
    @ExceptionHandler(AuthenticationException.class)
    public Result<?> handle(AuthenticationException ex, HttpServletRequest request) {
        warnExpected("auth", ResultCode.AUTH_AUTHENTICATION_FAILED.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.AUTH_AUTHENTICATION_FAILED);
    }

    /**
     * Spring Security 授权拒绝(已认证但无权限):预期内的安全事件,WARN 不打栈,返回 403。
     *
     * <p>与基类覆盖的 {@link java.nio.file.AccessDeniedException}(文件系统)是不同类,故在此单独处理。
     */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<?> handle(AccessDeniedException ex, HttpServletRequest request) {
        warnExpected("forbidden", ResultCode.FORBIDDEN.getCode(), ex.getMessage(), request);
        return Result.failed(ResultCode.FORBIDDEN);
    }

    // ==================== ResponseBodyAdvice ====================

    /**
     * 判断是否需要对响应体进行包装。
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
     * 将控制器返回值统一包装为 {@link Result} 结构。
     *
     * <p>已是 {@link Result} 类型的直接返回;{@code String} 类型需序列化为 JSON 字符串,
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
